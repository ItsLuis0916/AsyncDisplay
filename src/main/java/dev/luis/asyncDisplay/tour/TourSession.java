package dev.luis.asyncDisplay.tour;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCamera;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.npc.LegacySkin;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.render.EntityIds;
import dev.luis.asyncDisplay.render.PacketDisplay;
import dev.luis.asyncDisplay.sound.SoundCue;
import dev.luis.asyncDisplay.util.Placeholders;
import dev.luis.asyncDisplay.util.TextFormat;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

final class TourSession {

    enum Reason {
        FINISHED,
        SKIPPED,
        QUIT,
        DEATH,
        WORLD,
        INTERRUPTED,
        RELOAD,
        DISABLE
    }

    private static final int IDX_FLAGS = 0;
    private static final int IDX_NO_GRAVITY = 5;
    private static final int IDX_ARMOR_FLAGS = 15;
    private static final int IDX_SKIN_PARTS = 16;
    private static final byte FLAG_INVISIBLE = 0x20;
    private static final byte ARMOR_MARKER = 0x10;
    private static final double MAX_STEP = 7.0D;
    private static final int WRAP_OFF = 1000;

    private final Plugin plugin;
    private final TourManager manager;
    private final Player player;
    private final TourConfig tour;
    private final Tuning tuning;
    private final Supplier<Messages> messages;
    private final Supplier<SkinService> skins;
    private final int first;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final int cameraId = EntityIds.next();
    private final int npcId = EntityIds.next();
    private final UUID npcUuid = UUID.randomUUID();
    private final String npcProfile = "tour" + Integer.toHexString(npcId & 0xFFFFF);
    private final Keys keys;
    private final SoundCue wordSound;
    private SoundCue voice;
    private final Component hint;

    private Flow flow;
    private Narrator narrator;
    private boolean talkReady;
    private ScheduledTask task;
    private ItemDisplay seat;
    private World world;
    private Location origin;
    private Station.Spot home;
    private PacketDisplay bubble;
    private PacketDisplay tail;
    private int bubbleLines = 1;
    private boolean bubbleShown;
    private float bubbleSize;
    private double[] bubbleAt = new double[3];
    private boolean invisibleBefore;
    private boolean invulnerableBefore;
    private boolean flagsTouched;
    private boolean cameraOn;
    private boolean npcOn;
    private long last;
    private long lastHint;
    private long lastBar;
    private boolean barShown;
    private boolean decay;
    private boolean titled;
    private double doneFor;
    private boolean reached;
    private boolean frozen;
    private LookBreak lookBreak;
    private volatile Location viewEye;
    private boolean skipped;
    private float lastNpcYaw = Float.NaN;
    private int lastShown = -1;
    private int lastPage = -1;

    private double cx;
    private double cy;
    private double cz;
    private float cyaw;
    private float cpitch;
    private Station.Spot flightFrom;
    private Station.Spot flightTo;
    private double offYaw;
    private double offPitch;
    private float lastYaw;
    private float lastPitch;
    private float sentYaw = Float.NaN;
    private float sentPitch = Float.NaN;
    private double sentX = Double.NaN;
    private double sentY;
    private double sentZ;

    private double nx;
    private double ny;
    private double nz;
    private float nyaw;
    private Station.Spot npcTo;
    private double[][] route;
    private double[][] flyRoute;
    private double flyLength;
    private double routeLength;
    private double npcSentX;
    private double npcSentY;
    private double npcSentZ;

    TourSession(Plugin plugin, TourManager manager, Player player, TourConfig tour, Tuning tuning,
                Supplier<Messages> messages, Supplier<SkinService> skins, int first) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.tour = tour;
        this.tuning = tuning;
        this.messages = messages;
        this.skins = skins;
        this.first = first;
        this.keys = new Keys(tuning.exitHoldMillis());
        this.wordSound = SoundCue.parse(tuning.wordSound());
        this.hint = messages.get().text("tour.hint");
    }

    Player player() {
        return player;
    }

    boolean start() {
        origin = player.getLocation().clone();
        world = origin.getWorld();
        Location eye = player.getEyeLocation();
        home = new Station.Spot(eye.getX(), eye.getY(), eye.getZ(), origin.getYaw(), origin.getPitch());
        double yawRadians = Math.toRadians(origin.getYaw());
        cx = home.x() - Math.sin(yawRadians) * tuning.startForward();
        cy = home.y();
        cz = home.z() + Math.cos(yawRadians) * tuning.startForward();
        cyaw = home.yaw();
        cpitch = home.pitch();
        lastYaw = player.getYaw();
        lastPitch = player.getPitch();
        invisibleBefore = player.isInvisible();
        invulnerableBefore = player.isInvulnerable();
        manager.mark(player, invisibleBefore, invulnerableBefore);
        flagsTouched = true;
        player.setInvulnerable(true);
        player.setInvisible(true);
        seat = world.spawn(origin, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setVisibleByDefault(false);
        });
        player.showEntity(plugin, seat);
        if (!seat.addPassenger(player)) {
            end(Reason.INTERRUPTED);
            return false;
        }
        manager.hideFromOthers(player);
        spawnCamera();
        spawnNpc();
        cameraOn = true;
        send(new WrapperPlayServerCamera(cameraId));
        send(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE, 3.0F));
        lookBreak = new LookBreak(tuning.lookBreakDegrees());
        flow = new Flow(tour.stations().size(), first, this::flyMillis, this::holdMillis, tuning.exitFlyMillis());
        last = System.nanoTime();
        player.sendActionBar(hint);
        lastHint = last;
        task = player.getScheduler().runAtFixedRate(plugin, run -> tick(), () -> end(Reason.QUIT), 1L, 1L);
        if (task == null) {
            end(Reason.INTERRUPTED);
            return false;
        }
        return true;
    }

    private int flyMillis(int index) {
        Station.Spot target = index >= tour.stations().size() ? home : tour.stations().get(index).camera();
        if (jumps(index >= tour.stations().size(), target)) return tuning.exitFlyMillis();
        if (index >= tour.stations().size()) return 1800;
        Station station = tour.stations().get(index);
        if (station.npc() == null || !npcOn) return station.flyMillis();
        double[][] way = Pacing.route(nx, ny, nz, station);
        return Pacing.walkMillis(Pacing.length(way), tour.walkSpeed(), station.flyMillis());
    }

    private int holdMillis(int index) {
        return index >= tour.stations().size() ? 0 : tour.stations().get(index).holdMillis();
    }

    void input(Input input) {
        if (closed.get() || flow == null) return;
        apply(keys.update(input.isForward(), input.isSneak(), System.currentTimeMillis()));
    }

    void skip() {
        if (closed.get() || flow == null) return;
        flow.exit();
        skipped = true;
    }

    private void apply(int pressed) {
        if ((pressed & Keys.EXIT) != 0) skip();
    }

    private void tick() {
        if (closed.get()) return;
        try {
            step();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour stopped for " + player.getName() + ": " + exception);
            end(Reason.INTERRUPTED);
        }
    }

    private void step() {
        if (!player.isOnline() || !player.isInsideVehicle() || seat == null || !seat.isValid()) {
            end(player.isDead() ? Reason.DEATH : Reason.INTERRUPTED);
            return;
        }
        if (!player.getWorld().equals(world)) {
            end(Reason.WORLD);
            return;
        }
        long nanos = System.nanoTime();
        double millis = Math.min(100.0D, (nanos - last) / 1_000_000.0D);
        last = nanos;
        Input input = player.getCurrentInput();
        long now = System.currentTimeMillis();
        apply(keys.update(input.isForward(), input.isSneak(), now));
        if (closed.get()) return;
        double speed = keys.fast() ? tuning.fastFactor() : 1.0D;
        flow.tick(millis, speed, narrator == null || (narrator.done() && doneFor >= tuning.bubbleLingerMillis()));
        int events = flow.take();
        if ((events & Flow.FLIGHT) != 0) beginFlight();
        if ((events & Flow.HOLDING) != 0) beginHold();
        if ((events & Flow.FINISHED) != 0) {
            end(skipped ? Reason.SKIPPED : Reason.FINISHED);
            return;
        }
        if (narrator != null && !talkReady && (flow.phase() != Flow.Phase.FLY || flow.progress() >= tuning.talkStart())) {
            talkReady = true;
            showBubble();
        }
        if (narrator != null && talkReady) narrator.tick(millis, speed);
        moveCamera(millis);
        moveNpc();
        followBubble();
        speak(millis);
        hints();
    }

    private void beginFlight() {
        flightFrom = new Station.Spot(cx, cy, cz, cyaw, cpitch);
        flightTo = flow.outro() ? home : tour.stations().get(flow.target()).camera();
        frozen = false;
        lookBreak.reset();
        boolean cut = jumps(flow.outro(), flightTo);
        if (cut) flightFrom = flightTo;
        java.util.List<Station.Spot> flyVia = flow.outro() ? java.util.List.of()
                : tour.stations().get(flow.target()).flyVia();
        if (cut) flyVia = java.util.List.of();
        java.util.List<double[]> path = new ArrayList<>();
        path.add(new double[]{flightFrom.x(), flightFrom.y(), flightFrom.z()});
        for (Station.Spot spot : flyVia) path.add(new double[]{spot.x(), spot.y(), spot.z()});
        path.add(new double[]{flightTo.x(), flightTo.y(), flightTo.z()});
        flyRoute = path.toArray(new double[0][]);
        flyLength = Pacing.length(flyRoute);
        decay = true;
        Station station = flow.outro() ? null : tour.stations().get(flow.target());
        Station.Spot spot = station == null ? null : station.npc();
        npcTo = spot;
        if (cut && spot != null) place(spot.x(), spot.y(), spot.z(), spot.yaw());
        route = station == null ? null : Pacing.route(nx, ny, nz, station);
        routeLength = route == null ? 0.0D : Pacing.length(route);
        if (station == null) {
            narrator = null;
            hideBubble();
            return;
        }
        talk(station);
    }

    private String expand(String raw) {
        return Placeholders.apply(player, raw.replace("{player}", player.getName()));
    }

    private void talk(Station station) {
        List<String> pages = new ArrayList<>();
        for (String raw : station.text()) {
            String page = expand(raw);
            pages.add(Pacing.wrap(page, bubbleWidth(Narrator.plain(page).length())));
        }
        narrator = pages.isEmpty() ? null : new Narrator(pages, tuning.typeStepMillis(), tuning.pageGapMillis());
        voice = station.voice() == null ? wordSound : SoundCue.parse(station.voice());
        doneFor = 0.0D;
        lastShown = -1;
        lastPage = -1;
        talkReady = false;
        hideBubble();
    }

    private boolean jumps(boolean outro, Station.Spot to) {
        if (reached && !outro) return false;
        double dx = to.x() - cx;
        double dy = to.y() - cy;
        double dz = to.z() - cz;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return Approach.jump(distance, tuning.maxFlyDistance(), distance <= tuning.maxFlyDistance() && blocked(to));
    }

    private boolean blocked(Station.Spot to) {
        Location from = new Location(world, cx, cy, cz);
        Location target = new Location(world, to.x(), to.y(), to.z());
        if (!plugin.getServer().isOwnedByCurrentRegion(from) || !plugin.getServer().isOwnedByCurrentRegion(target)) {
            return true;
        }
        org.bukkit.util.Vector way = target.toVector().subtract(from.toVector());
        double length = way.length();
        if (length < 1.0E-3D) return false;
        return world.rayTraceBlocks(from, way.normalize(), length, org.bukkit.FluidCollisionMode.NEVER, true) != null;
    }

    private void beginHold() {
        reached = true;
        decay = false;
        Station station = tour.stations().get(flow.target());
        if (npcTo != null) place(npcTo.x(), npcTo.y(), npcTo.z(), npcTo.yaw());
        for (String raw : station.sounds()) cue(SoundCue.parse(raw), cx, cy, cz);
        announce(station);
        if (narrator != null) {
            send(new WrapperPlayServerEntityAnimation(npcId, WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_MAIN_ARM));
        }
    }

    private void announce(Station station) {
        if (!station.title().isBlank() || !station.subtitle().isBlank()) {
            titled = true;
            player.showTitle(Title.title(TextFormat.parse(expand(station.title())),
                    TextFormat.parse(expand(station.subtitle())),
                    Title.Times.times(Duration.ofMillis(tuning.titleInTicks() * 50L),
                            Duration.ofMillis(tuning.titleStayTicks() * 50L),
                            Duration.ofMillis(tuning.titleOutTicks() * 50L))));
        }
        String format = messages.get().raw("tour.chat").replace("{prefix}", messages.get().raw("prefix"));
        for (String line : station.chat()) {
            player.sendMessage(TextFormat.parse(Messages.fill(format, "line", expand(line))));
        }
    }

    private void cue(SoundCue cue, double x, double y, double z) {
        if (cue == null) return;
        player.playSound(new Location(world, x, y, z), cue.key(), cue.volume(), cue.pitch());
    }

    private void moveCamera(double millis) {
        Station.Spot from = flightFrom;
        Station.Spot to = flightTo;
        float baseYaw = cyaw;
        float basePitch = cpitch;
        if (to != null) {
            double eased = flow.phase() == Flow.Phase.FLY ? Ease.inOut(flow.progress()) : 1.0D;
            double[] at = Pacing.along(flyRoute, flyLength, eased);
            cx = at[0];
            cy = at[1];
            cz = at[2];
            if (!frozen) {
                baseYaw = Ease.lerpAngle(from.yaw(), to.yaw(), eased);
                basePitch = (float) Ease.lerp(from.pitch(), to.pitch(), eased);
                cyaw = baseYaw;
                cpitch = basePitch;
            }
        }
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        double moveYaw = Ease.wrap(yaw - lastYaw);
        double movePitch = pitch - lastPitch;
        offYaw += moveYaw;
        offPitch += movePitch;
        lastYaw = yaw;
        lastPitch = pitch;
        if (!frozen && to != null && flow.phase() == Flow.Phase.FLY
                && lookBreak.update(Ease.wrap(to.yaw() - from.yaw()), to.pitch() - from.pitch(), moveYaw, movePitch)) {
            offPitch = Math.max(-89.0D - basePitch, Math.min(89.0D - basePitch, offPitch));
            cyaw = Ease.wrap((float) (baseYaw + offYaw));
            cpitch = (float) (basePitch + offPitch);
            baseYaw = cyaw;
            basePitch = cpitch;
            offYaw = 0.0D;
            offPitch = 0.0D;
            frozen = true;
        }
        if (decay && !frozen) {
            double keep = 1.0D - Math.min(1.0D, millis / tuning.lookReturnMillis());
            offYaw *= keep;
            offPitch *= keep;
        }
        offYaw = Ease.wrap((float) offYaw);
        offPitch = Math.max(-89.0D - basePitch, Math.min(89.0D - basePitch, offPitch));
        float shownYaw = Ease.wrap((float) (baseYaw + offYaw));
        float shownPitch = (float) (basePitch + offPitch);
        publishEye(shownYaw, shownPitch);
        if (cx == sentX && cy == sentY && cz == sentZ && shownYaw == sentYaw && shownPitch == sentPitch) return;
        sentX = cx;
        sentY = cy;
        sentZ = cz;
        sentYaw = shownYaw;
        sentPitch = shownPitch;
        send(new WrapperPlayServerEntityTeleport(cameraId, new Vector3d(cx, cy, cz), shownYaw, shownPitch, false));
        send(new WrapperPlayServerEntityHeadLook(cameraId, shownYaw));
    }

    private void publishEye(float yaw, float pitch) {
        double ex = cx;
        double ey = cy;
        double ez = cz;
        if (flow.phase() == Flow.Phase.FLY && flightFrom != null && flightTo != null) {
            double ahead = Ease.inOut(flow.progressAhead(tuning.lookAheadMillis()));
            double[] at = Pacing.along(flyRoute, flyLength, ahead);
            ex = at[0];
            ey = at[1];
            ez = at[2];
        }
        viewEye = new Location(world, ex, ey, ez, yaw, pitch);
    }

    Location viewEye() {
        return tuning.cameraView() ? viewEye : null;
    }

    private void moveNpc() {
        if (!npcOn) return;
        double wanted = nyaw;
        if (flow.phase() == Flow.Phase.FLY && npcTo != null) {
            double eased = flow.progress();
            double[] at = Pacing.along(route, routeLength, eased);
            double tx = at[0];
            double ty = at[1];
            double tz = at[2];
            double dx = tx - nx;
            double dz = tz - nz;
            if (dx * dx + dz * dz > 1.0E-6D) wanted = Math.toDegrees(Math.atan2(-dx, dz));
            if (eased >= 0.92D) wanted = npcTo.yaw();
            nyaw = Ease.lerpAngle(nyaw, (float) wanted, 0.3D);
            nx = tx;
            ny = ty;
            nz = tz;
        } else if (npcTo != null) {
            nyaw = Ease.lerpAngle(nyaw, npcTo.yaw(), 0.3D);
        }
        double dx = nx - npcSentX;
        double dy = ny - npcSentY;
        double dz = nz - npcSentZ;
        if (dx == 0.0D && dy == 0.0D && dz == 0.0D && nyaw == lastNpcYaw) return;
        lastNpcYaw = nyaw;
        if (Math.abs(dx) > MAX_STEP || Math.abs(dy) > MAX_STEP || Math.abs(dz) > MAX_STEP) {
            send(new WrapperPlayServerEntityTeleport(npcId, new Vector3d(nx, ny, nz), nyaw, 0.0F, true));
        } else {
            send(new WrapperPlayServerEntityRelativeMoveAndRotation(npcId, dx, dy, dz, nyaw, 0.0F, true));
        }
        send(new WrapperPlayServerEntityHeadLook(npcId, nyaw));
        npcSentX = nx;
        npcSentY = ny;
        npcSentZ = nz;
    }

    private void place(double x, double y, double z, float yaw) {
        nx = x;
        ny = y;
        nz = z;
        nyaw = yaw;
        npcSentX = x;
        npcSentY = y;
        npcSentZ = z;
        lastNpcYaw = yaw;
        send(new WrapperPlayServerEntityTeleport(npcId, new Vector3d(x, y, z), yaw, 0.0F, true));
        send(new WrapperPlayServerEntityHeadLook(npcId, yaw));
    }

    private void speak(double millis) {
        if (narrator == null || bubble == null || !bubbleShown) return;
        if (narrator.done()) {
            doneFor += millis;
            if (doneFor >= tuning.bubbleLingerMillis()) {
                hideBubble();
                return;
            }
        }
        int words = narrator.words();
        if (words > 0 && voice != null) cue(voice, nx, ny + 1.6D, nz);
        int shown = narrator.shown();
        int page = narrator.page();
        if (page != lastPage) {
            lastPage = page;
            lastShown = shown;
            bubbleLines = Pacing.lines(narrator.plainPage());
            bubbleAt[0] = Double.NaN;
            bubble.sendMetadata(player, TextFormat.parse(narrator.padded(fill())), false);
            return;
        }
        if (shown == lastShown) return;
        lastShown = shown;
        bubble.sendTextTo(player, TextFormat.parse(narrator.padded(fill())));
    }

    private int bubbleWidth(int length) {
        return Pacing.bubbleWidth(length, tuning.bubbleCharWidth(), tuning.bubbleWidth(), tuning.bubbleMaxWidth());
    }

    private float bubbleSize() {
        double away = Math.sqrt((cx - nx) * (cx - nx) + (cy - ny) * (cy - ny) + (cz - nz) * (cz - nz));
        return (float) Math.max(tuning.bubbleScale(), away * tuning.bubblePerBlock());
    }

    private String fill() {
        return String.format("#%06X", tuning.bubbleBackground() & 0xFFFFFF);
    }

    private double bubbleY(float size) {
        return ny + tuning.bubbleHeight() + (bubbleLines * 9 + 2) * size / 80.0D;
    }

    private double tailY(float size) {
        return ny + tuning.bubbleHeight() + tuning.bubbleTail() * size / 40.0D;
    }

    private void showBubble() {
        if (bubbleShown) return;
        if (bubble == null) {
            bubble = new PacketDisplay(new Location(world, nx, ny + tuning.bubbleHeight(), nz));
            bubble.billboard((byte) 3);
            bubble.backgroundArgb(tuning.bubbleBackground() | 0xFF000000);
            bubble.textFlags(PacketDisplay.FLAG_SEE_THROUGH);
            bubble.lineWidth(WRAP_OFF);
            bubble.viewRange(4.0F);
            tail = new PacketDisplay(new Location(world, nx, ny + tuning.bubbleHeight(), nz));
            tail.billboard((byte) 3);
            tail.backgroundArgb(0);
            tail.textFlags(PacketDisplay.FLAG_SEE_THROUGH);
            tail.viewRange(4.0F);
            tail.text(TextFormat.parse("<" + fill() + ">" + tuning.bubbleTailText()));
        }
        bubbleLines = narrator == null ? 1 : Pacing.lines(narrator.plainPage());
        float size = bubbleSize();
        bubbleSize = size;
        bubble.scale(new Vector3f(size, size, size));
        bubble.location(new Location(world, nx, bubbleY(size), nz));
        tail.scale(new Vector3f(size, size, size));
        tail.location(new Location(world, nx, tailY(size), nz));
        bubbleAt = new double[]{nx, ny, nz};
        lastShown = -1;
        lastPage = -1;
        bubble.text(Component.empty());
        bubble.spawn(player);
        tail.spawn(player);
        bubbleShown = true;
    }

    private void followBubble() {
        if (!bubbleShown || bubble == null) return;
        float size = bubbleSize();
        boolean grown = Math.abs(size - bubbleSize) > bubbleSize * 0.04F;
        if (grown) {
            bubbleSize = size;
            bubble.scale(new Vector3f(size, size, size));
            tail.scale(new Vector3f(size, size, size));
        }
        boolean moved = nx != bubbleAt[0] || ny != bubbleAt[1] || nz != bubbleAt[2] || grown;
        if (moved) {
            bubbleAt = new double[]{nx, ny, nz};
            bubble.location(new Location(world, nx, bubbleY(size), nz));
            bubble.sendTeleport(player);
            tail.location(new Location(world, nx, tailY(size), nz));
            tail.sendTeleport(player);
        }
        if (grown) {
            bubble.sendTransform(player, false);
            tail.sendTransform(player, false);
        }
    }

    private void hideBubble() {
        if (!bubbleShown) return;
        bubble.despawn(player);
        tail.despawn(player);
        bubbleShown = false;
    }

    private void hints() {
        long nanos = System.nanoTime();
        double progress = keys.exitProgress(System.currentTimeMillis());
        if (progress > 0.0D) {
            if (nanos - lastBar < 50_000_000L) return;
            lastBar = nanos;
            barShown = true;
            int filled = (int) Math.round(progress * tuning.exitBarLength());
            player.sendActionBar(messages.get().text("tour.exit-bar", "bar",
                    "■".repeat(filled) + "□".repeat(Math.max(0, tuning.exitBarLength() - filled))));
            return;
        }
        boolean changed = barShown;
        barShown = false;
        if (!changed && nanos - lastHint < tuning.hintTicks() * 50_000_000L) return;
        lastHint = nanos;
        player.sendActionBar(hint);
    }

    private void spawnCamera() {
        send(new WrapperPlayServerSpawnEntity(cameraId, Optional.of(UUID.randomUUID()), EntityTypes.ARMOR_STAND,
                new Vector3d(cx, cy, cz), cpitch, cyaw, cyaw, 0, Optional.empty()));
        send(new WrapperPlayServerEntityMetadata(cameraId, List.of(
                new EntityData<>(IDX_FLAGS, EntityDataTypes.BYTE, FLAG_INVISIBLE),
                new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(IDX_ARMOR_FLAGS, EntityDataTypes.BYTE, ARMOR_MARKER))));
        send(new WrapperPlayServerUpdateAttributes(cameraId, List.of(new WrapperPlayServerUpdateAttributes.Property(
                Attributes.CAMERA_DISTANCE, 0.0D, new ArrayList<>()))));
        send(new WrapperPlayServerEntityHeadLook(cameraId, cyaw));
    }

    private void spawnNpc() {
        Station.Spot spot = first < tour.stations().size() ? tour.stations().get(first).npc() : null;
        double yawRadians = Math.toRadians(origin.getYaw());
        double x = origin.getX() - Math.sin(yawRadians) * 1.8D;
        double z = origin.getZ() + Math.cos(yawRadians) * 1.8D;
        float yaw = origin.getYaw() + 180.0F;
        SkinService service = skins.get();
        SkinSource source = SkinSource.parse(tuning.npcSkin());
        Texture texture = service == null || source == null || !source.loadable() ? null : service.get(source);
        List<TextureProperty> properties = texture == null ? List.of()
                : List.of(new TextureProperty("textures", texture.value(), texture.signature()));
        send(new WrapperPlayServerPlayerInfoUpdate(
                EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                        WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED),
                new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(new UserProfile(npcUuid, npcProfile, properties),
                        false, 0, GameMode.SURVIVAL, null, null)));
        send(new WrapperPlayServerTeams(npcProfile, WrapperPlayServerTeams.TeamMode.CREATE,
                new WrapperPlayServerTeams.ScoreBoardTeamInfo(Component.empty(), Component.empty(), Component.empty(),
                        WrapperPlayServerTeams.NameTagVisibility.NEVER, WrapperPlayServerTeams.CollisionRule.NEVER,
                        net.kyori.adventure.text.format.NamedTextColor.WHITE,
                        WrapperPlayServerTeams.OptionData.NONE), npcProfile));
        send(new WrapperPlayServerSpawnEntity(npcId, Optional.of(npcUuid), EntityTypes.PLAYER,
                new Vector3d(x, origin.getY(), z), 0.0F, yaw, yaw, 0, Optional.empty()));
        send(new WrapperPlayServerEntityMetadata(npcId, List.of(
                new EntityData<>(IDX_NO_GRAVITY, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(IDX_SKIN_PARTS, EntityDataTypes.BYTE, LegacySkin.skinParts(false)))));
        send(new WrapperPlayServerEntityHeadLook(npcId, yaw));
        nx = x;
        ny = origin.getY();
        nz = z;
        nyaw = yaw;
        npcSentX = x;
        npcSentY = ny;
        npcSentZ = z;
        lastNpcYaw = yaw;
        npcTo = spot;
        npcOn = true;
    }

    void end(Reason reason) {
        if (!closed.compareAndSet(false, true)) return;
        manager.forget(this);
        if (task != null) task.cancel();
        boolean online = player.isOnline();
        try {
            if (online && cameraOn) {
                send(new WrapperPlayServerCamera(player.getEntityId()));
                send(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE,
                        mode()));
            }
            if (online && reason != Reason.WORLD && reason != Reason.QUIT && reason != Reason.DISABLE
                    && origin != null) {
                send(new WrapperPlayServerPlayerRotation(origin.getYaw(), origin.getPitch()));
            }
            if (online) cleanPackets();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour cleanup (packets) for " + player.getName() + ": " + exception);
        }
        try {
            if (flagsTouched) {
                player.setInvisible(invisibleBefore);
                player.setInvulnerable(invulnerableBefore);
                manager.unmark(player);
            }
            manager.showToOthers(player);
            if (seat != null) {
                seat.removePassenger(player);
                seat.remove();
            }
            if (online && origin != null && reason != Reason.WORLD && reason != Reason.QUIT
                    && reason != Reason.DEATH && player.getWorld().equals(origin.getWorld())
                    && player.getLocation().distanceSquared(origin) > 0.0025D) {
                player.teleportAsync(origin);
            }
            if (online) {
                player.setAllowFlight(player.getAllowFlight());
                player.updateInventory();
                player.sendActionBar(Component.empty());
                if (titled) player.clearTitle();
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Tour cleanup for " + player.getName() + ": " + exception);
        }
        manager.ended(player, reason);
    }

    private void cleanPackets() {
        if (bubble != null && bubbleShown) {
            bubble.despawn(player);
            tail.despawn(player);
        }
        bubbleShown = false;
        if (npcOn) {
            send(new WrapperPlayServerDestroyEntities(npcId));
            send(new WrapperPlayServerTeams(npcProfile, WrapperPlayServerTeams.TeamMode.REMOVE,
                    Optional.empty()));
            send(new WrapperPlayServerPlayerInfoRemove(npcUuid));
            npcOn = false;
        }
        if (cameraOn) {
            send(new WrapperPlayServerDestroyEntities(cameraId));
            cameraOn = false;
        }
    }

    private float mode() {
        return switch (player.getGameMode()) {
            case SURVIVAL -> 0.0F;
            case CREATIVE -> 1.0F;
            case ADVENTURE -> 2.0F;
            case SPECTATOR -> 3.0F;
        };
    }

    private void send(PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
