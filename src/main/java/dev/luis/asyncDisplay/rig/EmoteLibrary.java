package dev.luis.asyncDisplay.rig;

import dev.luis.asyncDisplay.animation.Easing;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class EmoteLibrary {

    private final Map<String, Clip> clips;

    private EmoteLibrary(Map<String, Clip> clips) {
        this.clips = Collections.unmodifiableMap(clips);
    }

    public static EmoteLibrary read(List<ConfigurationSection> roots) {
        Map<String, Clip> clips = new LinkedHashMap<>();
        for (ConfigurationSection root : roots) {
            if (root == null) continue;
            Easing easing = Easing.parse(root.getString("default-ease"), Easing.LINEAR);
            String fallback = root.getString("default-fallback", "swing");
            ConfigurationSection emotes = root.getConfigurationSection("emotes");
            if (emotes == null) continue;
            for (String name : emotes.getKeys(false)) {
                ConfigurationSection section = emotes.getConfigurationSection(name);
                if (section != null) clips.put(key(name), Clip.read(key(name), section, easing, fallback));
            }
        }
        return new EmoteLibrary(clips);
    }

    private static String key(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public Clip get(String name) {
        return name == null ? null : clips.get(key(name));
    }

    public Map<String, String> fallbacks() {
        Map<String, String> result = new LinkedHashMap<>();
        clips.forEach((name, clip) -> result.put(name, clip.fallback()));
        return result;
    }

    public Set<String> loops() {
        return clips.values().stream().filter(Clip::loop).map(Clip::name).collect(Collectors.toSet());
    }

    public int size() {
        return clips.size();
    }
}
