package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.Reaction;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class EmotesPage {

    public record Slot(String key, String label, List<String> triggers, String add, String path, boolean rig,
                       String mode, String clear) {

        public boolean keyed() {
            return !path.isEmpty();
        }

        public boolean shows(boolean rigged) {
            return !rig || rigged;
        }
    }

    public static final String PREFIX = "@slot:";

    private EmotesPage() {
    }

    public static List<Slot> slots(ConfigurationSection layout) {
        List<Slot> slots = new ArrayList<>();
        ConfigurationSection all = layout == null ? null : layout.getConfigurationSection("slots");
        if (all == null) return slots;
        for (String key : all.getKeys(false)) {
            ConfigurationSection slot = all.getConfigurationSection(key);
            if (slot == null) continue;
            List<String> triggers = slot.getStringList("triggers");
            slots.add(new Slot(key, slot.getString("label", key), triggers,
                    slot.getString("add", triggers.isEmpty() ? "" : triggers.getFirst()), slot.getString("path", ""),
                    slot.getBoolean("rig", false), slot.getString("mode", "REACTION"), slot.getString("clear", "")));
        }
        return slots;
    }

    public static Slot slot(List<Slot> slots, String path) {
        if (path == null || !path.startsWith(PREFIX)) return null;
        String key = path.substring(PREFIX.length());
        for (Slot slot : slots) {
            if (slot.key().equals(key)) return slot;
        }
        return null;
    }

    public static String path(Slot slot) {
        return PREFIX + slot.key();
    }

    public static int reaction(List<Map<?, ?>> reactions, Slot slot) {
        if (slot.keyed()) return -1;
        for (int i = 0; i < reactions.size(); i++) {
            Map<?, ?> reaction = reactions.get(i);
            if (Effect.EMOTE.name().equals(upper(reaction.get("effect")))
                    && slot.triggers().contains(upper(reaction.get("trigger")))) return i;
        }
        return -1;
    }

    public static Set<Integer> owned(List<Map<?, ?>> reactions, List<Slot> slots) {
        Set<Integer> owned = new HashSet<>();
        for (Slot slot : slots) {
            int index = reaction(reactions, slot);
            if (index >= 0) owned.add(index);
        }
        return owned;
    }

    public static String current(ConfigurationSection config, Slot slot, String rigIdle, String none) {
        String value;
        if (slot.keyed()) {
            value = config.getString(slot.path(), slot.rig() ? rigIdle : "");
        } else {
            List<Map<?, ?>> reactions = config.getMapList(Reaction.KEY);
            int index = reaction(reactions, slot);
            value = index < 0 ? "" : Reaction.value(reactions.get(index).get("value"));
        }
        return value == null || value.isBlank() || value.trim().equalsIgnoreCase(none) ? "" : value.trim();
    }

    public static void apply(ConfigurationSection config, Slot slot, String emote) {
        if (slot.keyed()) {
            config.set(slot.path(), emote != null ? emote : slot.clear().isEmpty() ? null : slot.clear());
            return;
        }
        List<Map<?, ?>> reactions = new ArrayList<>(config.getMapList(Reaction.KEY));
        int index = reaction(reactions, slot);
        if (emote == null) {
            if (index >= 0) reactions.remove(index);
        } else if (index >= 0) {
            Map<Object, Object> changed = new LinkedHashMap<>(reactions.get(index));
            changed.put("value", emote);
            reactions.set(index, changed);
        } else {
            Map<String, Object> fresh = new LinkedHashMap<>();
            fresh.put("trigger", slot.add());
            fresh.put("effect", Effect.EMOTE.name());
            fresh.put("value", emote);
            reactions.add(fresh);
        }
        config.set(Reaction.KEY, reactions.isEmpty() ? null : reactions);
    }

    private static String upper(Object raw) {
        return raw == null ? "" : String.valueOf(raw).trim().toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
