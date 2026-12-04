package dev.luis.asyncDisplay.npc;

import dev.luis.asyncDisplay.life.Reaction;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class EmoteSupport {

    private static final String ARMS = "npc.emotes.arm-entities";

    private EmoteSupport() {
    }

    public static String entity(ConfigurationSection object) {
        String entity = object.getString("entity", "minecraft:player").toLowerCase(Locale.ROOT);
        return entity.substring(entity.indexOf(':') + 1);
    }

    public static List<Emote> supported(String entity, ConfigurationSection config) {
        boolean arms = config.getStringList(ARMS).contains(entity);
        return Arrays.stream(Emote.values()).filter(emote -> arms || !emote.needsArm()).toList();
    }

    public static List<Emote> playable(List<Emote> supported, boolean rigged) {
        return rigged ? supported : supported.stream().filter(emote -> !emote.rigOnly()).toList();
    }

    public static String keys(List<Emote> emotes) {
        return emotes.stream().map(Emote::key).collect(Collectors.joining(", "));
    }

    public static Set<Emote> unsupported(ConfigurationSection object, ConfigurationSection config) {
        Set<Emote> wanted = new LinkedHashSet<>();
        wanted.add(Emote.parse(object.getString("emote.idle")));
        for (Map<?, ?> reaction : object.getMapList(Reaction.KEY)) {
            if ("EMOTE".equalsIgnoreCase(String.valueOf(reaction.get("effect")))) {
                wanted.addAll(Emote.chain(String.valueOf(reaction.get("value"))));
            }
        }
        wanted.remove(null);
        wanted.removeAll(supported(entity(object), config));
        return wanted;
    }
}
