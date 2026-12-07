package dev.luis.asyncDisplay.dialog;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Map;

public final class FieldFilter {

    private FieldFilter() {
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect) {
        return fits(field, trigger, effect, "", "", "");
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect, String target) {
        return fits(field, trigger, effect, target, "", "");
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect, String kind, String action) {
        return fits(field, trigger, effect, "", kind, action);
    }

    public static boolean fits(Map<?, ?> field, String trigger, String effect, String target, String kind,
                               String action) {
        return listed(field.get("triggers"), trigger) && listed(field.get("effects"), effect)
                && listed(field.get("targets"), target) && listed(field.get("kinds"), kind)
                && listed(field.get("actions"), action);
    }

    public static boolean shows(Map<?, ?> field, String content) {
        return listed(field.get("content"), content);
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect) {
        return useful(form, trigger, effect, "", "", "");
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect, String target) {
        return useful(form, trigger, effect, target, "", "");
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect, String kind,
                                 String action) {
        return useful(form, trigger, effect, "", kind, action);
    }

    public static boolean useful(ConfigurationSection form, String trigger, String effect, String target,
                                 String kind, String action) {
        List<Map<?, ?>> fields = form.getMapList("fields");
        return fields.isEmpty() || fields.stream().anyMatch(field -> fits(field, trigger, effect, target, kind, action));
    }

    private static boolean listed(Object allowed, String value) {
        return !(allowed instanceof List<?> list) || list.stream().anyMatch(entry -> String.valueOf(entry).equals(value));
    }
}
