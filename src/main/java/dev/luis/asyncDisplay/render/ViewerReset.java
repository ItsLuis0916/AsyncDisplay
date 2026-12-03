package dev.luis.asyncDisplay.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

final class ViewerReset {

    private ViewerReset() {
    }

    static List<UUID> drain(Queue<UUID> queue) {
        Set<UUID> found = new LinkedHashSet<>();
        UUID next;
        while ((next = queue.poll()) != null) found.add(next);
        return new ArrayList<>(found);
    }

    static Map<UUID, Viewer> snapshot(Map<UUID, Viewer> online, List<UUID> reborn) {
        Map<UUID, Viewer> snapshot = new HashMap<>(online);
        reborn.forEach(snapshot::remove);
        return snapshot;
    }

    static void guard(Runnable stage) {
        try {
            stage.run();
        } catch (RuntimeException ignored) {
        }
    }
}
