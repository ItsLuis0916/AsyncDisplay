package dev.luis.asyncDisplay.object;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class Groups {

    public static final String KEY = "group";
    public static final String NONE = "none";
    public static final int MAX = 32;

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1," + MAX + "}");

    private Groups() {
    }

    public static String of(ConfigurationSection config) {
        return clean(config.getString(KEY, ""));
    }

    public static String clean(String raw) {
        if (raw == null) return "";
        String name = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '-').replaceAll("[^a-z0-9_-]", "");
        if (name.length() > MAX) name = name.substring(0, MAX);
        return name.equals(NONE) ? "" : name;
    }

    public static boolean valid(String raw) {
        return raw != null && NAME.matcher(raw).matches() && !raw.equals(NONE);
    }

    public static void set(ConfigurationSection config, String group) {
        config.set(KEY, group == null || group.isEmpty() ? null : group);
    }

    public static SortedSet<String> all(Collection<DisplayObject> objects) {
        SortedSet<String> groups = new TreeSet<>();
        for (DisplayObject object : objects) {
            String group = of(object.config());
            if (!group.isEmpty()) groups.add(group);
        }
        return groups;
    }

    public static String adopted(ConfigurationSection before, ConfigurationSection after,
                                 Function<String, DisplayObject> lookup) {
        String to = target(after);
        if (to.isEmpty() || to.equals(target(before))) return null;
        DisplayObject parent = lookup.apply(to);
        String group = parent == null ? "" : of(parent.config());
        return group.isEmpty() || group.equals(of(after)) ? null : group;
    }

    public static List<String> followers(Collection<DisplayObject> objects, String name) {
        Map<String, List<String>> children = new HashMap<>();
        for (DisplayObject object : objects) {
            String to = target(object.config());
            if (!to.isEmpty()) children.computeIfAbsent(to, key -> new ArrayList<>()).add(object.name());
        }
        List<String> found = new ArrayList<>();
        Set<String> seen = new HashSet<>(Set.of(name));
        Deque<String> open = new ArrayDeque<>(List.of(name));
        for (int depth = 0; depth < Attach.DEPTH && !open.isEmpty(); depth++) {
            Deque<String> next = new ArrayDeque<>();
            for (String parent : open) {
                for (String child : children.getOrDefault(parent, List.of())) {
                    if (seen.add(child)) {
                        found.add(child);
                        next.add(child);
                    }
                }
            }
            open = next;
        }
        found.sort(null);
        return found;
    }

    private static String target(ConfigurationSection config) {
        return config.getString("attach.to", "").trim().toLowerCase(Locale.ROOT);
    }
}
