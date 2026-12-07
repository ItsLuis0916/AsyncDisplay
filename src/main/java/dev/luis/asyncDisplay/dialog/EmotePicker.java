package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.npc.Emote;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EmotePicker {

    public static final String OTHER = "other";

    public enum Mode { REACTION, IDLE, CLIP, SPAWN }

    public record Group(String key, String label, String about, List<Emote> emotes) {
    }

    private EmotePicker() {
    }

    public static Mode mode(Map<?, ?> spec) {
        if (spec.containsKey("clips")) return Mode.CLIP;
        return "NONE".equals(String.valueOf(spec.get("default"))) ? Mode.IDLE : Mode.REACTION;
    }

    public static List<Emote> shown(Mode mode, List<Emote> supported, boolean rigCapable) {
        boolean loops = mode == Mode.IDLE || mode == Mode.CLIP;
        return supported.stream()
                .filter(emote -> rigCapable || !emote.rigOnly())
                .filter(emote -> loops || !emote.loop())
                .toList();
    }

    public static List<Group> groups(List<Map<?, ?>> spec, List<Emote> shown) {
        Set<Emote> placed = new HashSet<>();
        Map<String, List<Emote>> members = new LinkedHashMap<>();
        for (Map<?, ?> group : spec) {
            List<Emote> list = new ArrayList<>();
            if (group.get("emotes") instanceof List<?> keys) {
                for (Object key : keys) {
                    Emote emote = Emote.parse(String.valueOf(key));
                    if (emote != null && shown.contains(emote) && placed.add(emote)) list.add(emote);
                }
            }
            members.put(String.valueOf(group.get("key")), list);
        }
        List<Emote> rest = members.computeIfAbsent(OTHER, key -> new ArrayList<>());
        for (Emote emote : shown) {
            if (!placed.contains(emote)) rest.add(emote);
        }
        List<Group> groups = new ArrayList<>();
        for (Map<?, ?> group : spec) {
            String key = String.valueOf(group.get("key"));
            List<Emote> list = members.get(key);
            if (list.isEmpty()) continue;
            groups.add(new Group(key, String.valueOf(group.get("label")), String.valueOf(group.get("about")),
                    List.copyOf(list)));
        }
        return groups;
    }

    public static int index(List<Group> groups, Emote emote) {
        if (emote == null) return 0;
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).emotes().contains(emote)) return i;
        }
        return 0;
    }
}
