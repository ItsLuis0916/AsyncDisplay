package dev.luis.asyncDisplay.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

final class EditorMarks {

    static final String NOTHING = "";

    private final Map<UUID, String> editors = new ConcurrentHashMap<>();
    private final Queue<UUID> left = new ConcurrentLinkedQueue<>();
    final Map<String, PacketBoard> labels = new HashMap<>();
    final Map<UUID, Set<String>> lit = new HashMap<>();

    static double stacked(double top, double child, double row) {
        return Math.max(top, child + row);
    }

    void editor(UUID uuid, String highlight) {
        editors.put(uuid, highlight == null ? NOTHING : highlight);
    }

    boolean editing(UUID uuid) {
        return editors.containsKey(uuid);
    }

    void off(UUID uuid) {
        if (editors.remove(uuid) != null) left.add(uuid);
    }

    List<UUID> drainLeft() {
        List<UUID> gone = new ArrayList<>();
        UUID next;
        while ((next = left.poll()) != null) gone.add(next);
        return gone;
    }

    Map<UUID, Viewer> viewers(Map<UUID, Viewer> online) {
        Map<UUID, Viewer> viewers = new HashMap<>();
        for (UUID uuid : editors.keySet()) {
            Viewer viewer = online.get(uuid);
            if (viewer != null) viewers.put(uuid, viewer);
        }
        return viewers;
    }

    Map<UUID, String> highlights() {
        return editors;
    }

    boolean idle() {
        return editors.isEmpty() && labels.isEmpty() && lit.isEmpty() && left.isEmpty();
    }

    void clear() {
        labels.values().forEach(PacketBoard::remove);
        labels.clear();
        lit.clear();
    }
}
