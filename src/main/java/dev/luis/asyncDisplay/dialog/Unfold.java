package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.life.Effect;
import dev.luis.asyncDisplay.life.Pages;
import dev.luis.asyncDisplay.life.Reaction;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class Unfold {

    private static final String TEXT = "text";
    private static final String EFFECT = "effect";
    private static final String TRANSITION = "transition";
    private static final String OWN = "animation.transition";

    private Unfold() {
    }

    static boolean turns(ConfigurationSection config) {
        for (Map<?, ?> reaction : config.getMapList(Reaction.KEY)) {
            if (Effect.PAGE.name().equalsIgnoreCase(String.valueOf(reaction.get(EFFECT)))) return true;
        }
        return false;
    }

    static void apply(YamlConfiguration config, ConfigurationSection template) {
        if (template == null) return;
        List<Object> pages = new ArrayList<>(config.getList(Pages.KEY, List.of()));
        if (pages.isEmpty()) {
            pages.add(config.isList(TEXT) ? config.getStringList(TEXT) : List.of(config.getString(TEXT, "")));
        }
        if (pages.size() < 2) pages.add(template.getStringList("page"));
        config.set(Pages.KEY, pages);
        config.set(Pages.CLICK, false);
        config.set(Pages.EVERY, null);
        List<Map<?, ?>> reactions = new ArrayList<>();
        for (Map<?, ?> reaction : config.getMapList(Reaction.KEY)) {
            if (!Effect.PAGE.name().equalsIgnoreCase(String.valueOf(reaction.get(EFFECT)))) reactions.add(reaction);
        }
        reactions.addAll(template.getMapList(Reaction.KEY));
        config.set(Reaction.KEY, reactions);
        ConfigurationSection transition = template.getConfigurationSection(TRANSITION);
        if (transition == null || config.contains(OWN + ".type")) return;
        for (String key : transition.getKeys(false)) config.set(OWN + "." + key, transition.get(key));
    }
}
