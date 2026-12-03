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

final class Outbox {

    private static final int BUNDLE_LIMIT = 4000;

    private final Map<Player, List<PacketWrapper<?>>> pending = new LinkedHashMap<>();

    void add(Player player, PacketWrapper<?> packet) {
        pending.computeIfAbsent(player, ignored -> new ArrayList<>()).add(packet);
    }

    int size() {
        int size = 0;
        for (List<PacketWrapper<?>> packets : pending.values()) size += packets.size();
        return size;
    }

    int flush() {
        int sent = 0;
        for (Map.Entry<Player, List<PacketWrapper<?>>> entry : pending.entrySet()) {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(entry.getKey());
            if (user == null) continue;
            List<PacketWrapper<?>> packets = entry.getValue();
            for (int from = 0; from < packets.size(); from += BUNDLE_LIMIT) {
                List<PacketWrapper<?>> chunk = packets.subList(from, Math.min(packets.size(), from + BUNDLE_LIMIT));
                boolean bundled = chunk.size() > 1;
                if (bundled) user.writePacket(new WrapperPlayServerBundle());
                chunk.forEach(user::writePacket);
                if (bundled) user.writePacket(new WrapperPlayServerBundle());
            }
            user.flushPackets();
            sent += packets.size();
        }
        pending.clear();
        return sent;
    }
}
