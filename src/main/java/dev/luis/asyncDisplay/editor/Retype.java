package dev.luis.asyncDisplay.editor;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Retype {

    public static final List<String> CONTENTS = List.of("TEXT", "ITEM", "BLOCK", "IMAGE");

    private static final String STYLE = "style";

    private Retype() {
    }

    public static void apply(ConfigurationSection config, ConfigurationSection defaults, String content) {
        String key = content.toUpperCase(Locale.ROOT);
        config.set("content", key);
        ConfigurationSection own = defaults == null ? null : defaults.getConfigurationSection(key.toLowerCase(Locale.ROOT));
        if (own == null) return;
        for (Map.Entry<String, Object> entry : own.getValues(true).entrySet()) {
            String path = entry.getKey();
            if (entry.getValue() instanceof ConfigurationSection || path.equals(STYLE) || path.startsWith(STYLE + ".")) continue;
            if (blank(config.get(path))) config.set(path, entry.getValue());
        }
    }

    private static boolean blank(Object value) {
        return value == null || value instanceof String text && text.isBlank()
                || value instanceof List<?> list && list.isEmpty();
    }
}
