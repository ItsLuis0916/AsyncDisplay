package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Map;

public final class FieldFilter {

    private FieldFilter() {
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect) {
        return fits(field, trigger, effect, "");
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect, String target) {
        return listed(field.get("triggers"), trigger) && listed(field.get("effects"), effect)
                && listed(field.get("targets"), target);
    }

    public static boolean shows(Map<?, ?> field, String content) {
        return listed(field.get("content"), content);
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect) {
        return useful(form, trigger, effect, "");
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect, String target) {
        List<Map<?, ?>> fields = form.getMapList("fields");
        return fields.isEmpty() || fields.stream().anyMatch(field -> fits(field, trigger, effect, target));
    }

    private static boolean listed(Object allowed, String value) {
        return !(allowed instanceof List<?> list) || list.stream().anyMatch(entry -> String.valueOf(entry).equals(value));
    }
}
