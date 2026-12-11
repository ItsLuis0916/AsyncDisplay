package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBundle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

final class Outbox {

    private static final int BUNDLE_LIMIT = 4000;

    private final Map<Player, List<PacketWrapper<?>>> pending = new LinkedHashMap<>();
    private final BiConsumer<Player, List<PacketWrapper<?>>> sink;

    Outbox() {
        this(Outbox::write);
    }

    Outbox(BiConsumer<Player, List<PacketWrapper<?>>> sink) {
        this.sink = sink;
    }

    void add(Player player, PacketWrapper<?> packet) {
        pending.computeIfAbsent(player, ignored -> new ArrayList<>()).add(packet);
    }

    void addAll(Player player, List<PacketWrapper<?>> packets) {
        if (packets.isEmpty()) return;
        pending.computeIfAbsent(player, ignored -> new ArrayList<>()).addAll(packets);
    }

    int size() {
        int size = 0;
        for (List<PacketWrapper<?>> packets : pending.values()) size += packets.size();
        return size;
    }

    int flush() {
        if (pending.isEmpty()) return 0;
        List<Map.Entry<Player, List<PacketWrapper<?>>>> batch = new ArrayList<>(pending.entrySet());
        pending.clear();
        int sent = 0;
        for (Map.Entry<Player, List<PacketWrapper<?>>> entry : batch) {
            try {
                sink.accept(entry.getKey(), entry.getValue());
                sent += entry.getValue().size();
            } catch (RuntimeException ignored) {
            }
        }
        return sent;
    }

    static List<PacketWrapper<?>> expand(List<PacketWrapper<?>> packets) {
        List<PacketWrapper<?>> all = null;
        for (int i = 0; i < packets.size(); i++) {
            PacketWrapper<?> packet = packets.get(i);
            if (all == null && packet instanceof Twin) all = new ArrayList<>(packets.subList(0, i));
            if (all == null) continue;
            all.add(packet);
            if (packet instanceof Twin pair) all.add(pair.twin());
        }
        return all == null ? packets : all;
    }

    private static List<PacketWrapper<?>> allowed(UUID viewer, List<PacketWrapper<?>> packets) {
        List<PacketWrapper<?>> kept = null;
        for (int i = 0; i < packets.size(); i++) {
            PacketWrapper<?> packet = packets.get(i);
            boolean pass = ClientCost.pass(viewer, packet);
            if (!pass && kept == null) kept = new ArrayList<>(packets.subList(0, i));
            else if (pass && kept != null) kept.add(packet);
        }
        return kept == null ? packets : kept;
    }

    private static void write(Player player, List<PacketWrapper<?>> raw) {
        List<PacketWrapper<?>> packets = expand(raw);
        if (Perf.on()) Perf.packet(player, PacketDisplay.reachable(player), packets.size() + (packets.size() > 1 ? 2 : 0));
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (user == null) return;
        packets = allowed(player.getUniqueId(), packets);
        if (packets.isEmpty()) return;
        try {
            for (int from = 0; from < packets.size(); from += BUNDLE_LIMIT) {
                List<PacketWrapper<?>> chunk = packets.subList(from, Math.min(packets.size(), from + BUNDLE_LIMIT));
                boolean bundled = chunk.size() > 1;
                if (bundled) user.writePacket(new WrapperPlayServerBundle());
                try {
                    chunk.forEach(user::writePacket);
                } finally {
                    if (bundled) user.writePacket(new WrapperPlayServerBundle());
                }
            }
        } finally {
            user.flushPackets();
        }
    }
}
