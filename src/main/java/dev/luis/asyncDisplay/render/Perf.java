package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;

import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;

public final class Perf extends PacketListenerAbstract {

    public record Report(double seconds, long serverTicks, long ourTicks, double mainMicrosPerTick,
                         double mainBytesPerTick, long mainTasks, double asyncMicrosPerTick, long asyncMaxMicros,
                         double asyncBytesPerTick, int realPlayers, int fakePlayers, double maxPacketsPerSecond,
                         double avgPacketsPerSecond, double fakeMaxPacketsPerSecond, double maxBytesPerSecond,
                         double avgBytesPerSecond, double placeholdersPerSecond, double[] stageMicrosPerTick,
                         double[] effectUpdatesPerSecond, double[] effectCharsPerSecond, double effectSentPerSecond,
                         double effectCulledPerSecond) {
    }

    private static final com.sun.management.ThreadMXBean THREADS = threads();

    private static volatile boolean on;
    private static volatile long startedNanos;
    private static final LongAdder mainNanos = new LongAdder();
    private static final LongAdder mainBytes = new LongAdder();
    private static final LongAdder mainTasks = new LongAdder();
    private static final LongAdder asyncNanos = new LongAdder();
    private static final LongAdder asyncBytes = new LongAdder();
    private static final LongAdder asyncTicks = new LongAdder();
    private static final AtomicLong asyncMax = new AtomicLong();
    private static final LongAdder placeholders = new LongAdder();
    private static final int STAGES = 7;
    private static final LongAdder[] stages = adders(STAGES);
    private static final Map<UUID, LongAdder> real = new ConcurrentHashMap<>();
    private static final Map<UUID, LongAdder> fake = new ConcurrentHashMap<>();
    private static final Map<UUID, LongAdder> bytes = new ConcurrentHashMap<>();
    private static final int EFFECTS = 16;
    private static final LongAdder[] effectUpdates = adders(EFFECTS);
    private static final LongAdder[] effectChars = adders(EFFECTS);
    private static final LongAdder effectSent = new LongAdder();
    private static final LongAdder effectCulled = new LongAdder();

    public Perf() {
        super(PacketListenerPriority.MONITOR);
    }

    private static com.sun.management.ThreadMXBean threads() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        return bean instanceof com.sun.management.ThreadMXBean sun && sun.isThreadAllocatedMemorySupported() ? sun : null;
    }

    public static boolean on() {
        return on;
    }

    public static void start() {
        mainNanos.reset();
        mainBytes.reset();
        mainTasks.reset();
        asyncNanos.reset();
        asyncBytes.reset();
        asyncTicks.reset();
        asyncMax.set(0L);
        placeholders.reset();
        for (LongAdder stage : stages) stage.reset();
        for (LongAdder count : effectUpdates) count.reset();
        for (LongAdder count : effectChars) count.reset();
        effectSent.reset();
        effectCulled.reset();
        real.clear();
        fake.clear();
        bytes.clear();
        startedNanos = System.nanoTime();
        on = true;
    }

    public static Report stop(long serverTicks) {
        on = false;
        double seconds = Math.max(1.0E-9D, (System.nanoTime() - startedNanos) / 1.0E9D);
        long ticks = Math.max(1L, serverTicks);
        long ours = Math.max(1L, asyncTicks.sum());
        return new Report(seconds, serverTicks, asyncTicks.sum(),
                mainNanos.sum() / 1000.0D / ticks, mainBytes.sum() / (double) ticks, mainTasks.sum(),
                asyncNanos.sum() / 1000.0D / ours, asyncMax.get() / 1000L, asyncBytes.sum() / (double) ours,
                real.size(), fake.size(), max(real) / seconds, avg(real) / seconds, max(fake) / seconds,
                max(only(bytes)) / seconds, avg(only(bytes)) / seconds, placeholders.sum() / seconds,
                perTick(ours), perSecond(effectUpdates, seconds), perSecond(effectChars, seconds),
                effectSent.sum() / seconds, effectCulled.sum() / seconds);
    }

    private static LongAdder[] adders(int size) {
        LongAdder[] all = new LongAdder[size];
        for (int i = 0; i < size; i++) all[i] = new LongAdder();
        return all;
    }

    private static double[] perSecond(LongAdder[] counts, double seconds) {
        double[] all = new double[counts.length];
        for (int i = 0; i < counts.length; i++) all[i] = counts[i].sum() / seconds;
        return all;
    }

    public static void effect(int type, int chars) {
        if (!on || type < 0 || type >= EFFECTS) return;
        effectUpdates[type].increment();
        effectChars[type].add(chars);
    }

    static void effectSend(boolean sent) {
        if (!on) return;
        (sent ? effectSent : effectCulled).increment();
    }

    private static double[] perTick(long ticks) {
        double[] all = new double[STAGES];
        for (int i = 0; i < STAGES; i++) all[i] = stages[i].sum() / 1000.0D / ticks;
        return all;
    }

    static void stage(int index, Runnable body) {
        if (!on) {
            ViewerReset.guard(body);
            return;
        }
        long before = System.nanoTime();
        ViewerReset.guard(body);
        stages[index].add(System.nanoTime() - before);
    }

    private static Map<UUID, LongAdder> only(Map<UUID, LongAdder> counts) {
        Map<UUID, LongAdder> kept = new ConcurrentHashMap<>(counts);
        kept.keySet().retainAll(real.keySet());
        return kept;
    }

    private static long max(Map<UUID, LongAdder> counts) {
        long best = 0L;
        for (LongAdder count : counts.values()) best = Math.max(best, count.sum());
        return best;
    }

    private static double avg(Map<UUID, LongAdder> counts) {
        if (counts.isEmpty()) return 0.0D;
        long total = 0L;
        for (LongAdder count : counts.values()) total += count.sum();
        return total / (double) counts.size();
    }

    static long allocated() {
        return THREADS == null ? 0L : THREADS.getCurrentThreadAllocatedBytes();
    }

    public static Consumer<ScheduledTask> main(Consumer<ScheduledTask> body) {
        if (!on) return body;
        return task -> {
            long bytesBefore = allocated();
            long before = System.nanoTime();
            try {
                body.accept(task);
            } finally {
                mainNanos.add(System.nanoTime() - before);
                mainBytes.add(allocated() - bytesBefore);
                mainTasks.increment();
            }
        };
    }

    static void async(long nanos, long allocatedBytes) {
        asyncNanos.add(nanos);
        asyncBytes.add(allocatedBytes);
        asyncTicks.increment();
        asyncMax.accumulateAndGet(nanos, Math::max);
    }

    public static void placeholder() {
        if (on) placeholders.increment();
    }

    static void packet(Player player, boolean reachable, int count) {
        if (!on) return;
        (reachable ? real : fake).computeIfAbsent(player.getUniqueId(), ignored -> new LongAdder()).add(count);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!on) return;
        UUID uuid = event.getUser().getUUID();
        Object buffer = event.getByteBuf();
        if (uuid == null || buffer == null) return;
        bytes.computeIfAbsent(uuid, ignored -> new LongAdder()).add(ByteBufHelper.readableBytes(buffer));
    }
}
