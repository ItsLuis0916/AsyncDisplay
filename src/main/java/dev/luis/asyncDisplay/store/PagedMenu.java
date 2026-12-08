package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.interact.ClickAction;
import dev.luis.asyncDisplay.interact.ClickCommand;
import dev.luis.asyncDisplay.menu.MenuSpec;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class PagedMenu {

    static final Pattern FOUND = Pattern.compile("(?m)^\\s*\"?interactive\"?\\s*:");
    private static final String INTERACTIVE = "animation.interactive";
    private static final String PAGES = INTERACTIVE + ".pages";
    private static final int NAME_LENGTH = 32;
    private static final String OFF = "none";

    private PagedMenu() {
    }

    static boolean convert(YamlConfiguration config) {
        if (!config.contains(INTERACTIVE)) return false;
        ConfigurationSection pages = config.getConfigurationSection(PAGES);
        if (!"HOLOGRAM".equalsIgnoreCase(config.getString("type", "HOLOGRAM"))
                || !"TEXT".equalsIgnoreCase(config.getString("content", "TEXT"))
                || !config.getBoolean(INTERACTIVE + ".enabled", false)
                || pages == null || pages.getKeys(false).isEmpty()) {
            config.set(INTERACTIVE, null);
            emptyAnimation(config);
            return true;
        }

        List<String> order = new ArrayList<>(pages.getKeys(false));
        Map<String, String> names = new LinkedHashMap<>();
        for (String page : order) names.put(page, name(page, names.values()));

        Map<String, Object> menuPages = new LinkedHashMap<>();
        for (int i = 0; i < order.size(); i++) {
            String page = order.get(i);
            String next = names.get(order.get(Math.floorMod(i + 1, order.size())));
            String previous = names.get(order.get(Math.floorMod(i - 1, order.size())));
            List<Map<String, Object>> buttons = new ArrayList<>();
            ConfigurationSection section = pages.getConfigurationSection(page);
            List<?> lines = section == null ? List.of() : section.getList("lines", List.of());
            for (Object line : lines) buttons.add(button(line, names, next, previous));
            Map<String, Object> menuPage = new LinkedHashMap<>();
            menuPage.put("title", "");
            menuPage.put("buttons", buttons);
            menuPages.put(names.get(page), menuPage);
        }

        config.set("type", "MENU");
        config.set("content", null);
        config.set(MenuSpec.KEY + ".layout", MenuSpec.Layout.LIST.name());
        config.set(MenuSpec.KEY + ".start", names.get(order.getFirst()));
        config.set(MenuSpec.KEY + ".back.auto", false);
        copy(config, INTERACTIVE + ".hover.scale", MenuSpec.KEY + ".hover.scale");
        copy(config, INTERACTIVE + ".hover.duration-millis", MenuSpec.KEY + ".hover.millis");
        copy(config, INTERACTIVE + ".click.cooldown-millis", MenuSpec.KEY + ".click-cooldown-millis");
        sound(config, INTERACTIVE + ".hover.sound", MenuSpec.KEY + ".sounds.hover", false);
        sound(config, INTERACTIVE + ".click.sound", MenuSpec.KEY + ".sounds.click", true);
        config.set(MenuSpec.KEY + ".pages", menuPages);
        config.set(INTERACTIVE, null);
        emptyAnimation(config);
        return true;
    }

    private static void emptyAnimation(YamlConfiguration config) {
        ConfigurationSection animation = config.getConfigurationSection("animation");
        if (animation != null && animation.getKeys(false).stream().allMatch(key -> key.equals("enabled"))) {
            config.set("animation", null);
        }
    }

    private static Map<String, Object> button(Object line, Map<String, String> names, String next, String previous) {
        Map<String, Object> button = new LinkedHashMap<>();
        button.put("kind", MenuSpec.Kind.TEXT.name());
        if (!(line instanceof Map<?, ?> map)) {
            button.put("label", line == null ? "" : String.valueOf(line));
            return button;
        }
        button.put("label", map.get("text") == null ? "" : String.valueOf(map.get("text")));
        if (map.get("hover-text") != null) button.put("hover-label", String.valueOf(map.get("hover-text")));
        ClickCommand click = ClickCommand.parse(map.get("click") == null ? null : String.valueOf(map.get("click")));
        if (click == null) return button;
        if (click.action() == ClickAction.PAGE_NEXT || click.action() == ClickAction.PAGE_PREV) {
            button.put("action", MenuSpec.Action.PAGE.name());
            button.put("value", click.action() == ClickAction.PAGE_NEXT ? next : previous);
        } else if (click.action() == ClickAction.PAGE) {
            button.put("action", MenuSpec.Action.PAGE.name());
            button.put("value", names.getOrDefault(click.value(), name(click.value(), List.of())));
        } else {
            button.put("action", MenuSpec.Action.parse(click.action().name()).name());
            button.put("value", click.value());
        }
        return button;
    }

    private static String name(String raw, java.util.Collection<String> taken) {
        String base = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "-");
        if (base.isEmpty()) base = "page";
        if (base.length() > NAME_LENGTH) base = base.substring(0, NAME_LENGTH);
        String name = base;
        for (int i = 2; taken.contains(name); i++) {
            String suffix = "-" + i;
            name = base.substring(0, Math.min(base.length(), NAME_LENGTH - suffix.length())) + suffix;
        }
        return name;
    }

    private static void copy(YamlConfiguration config, String from, String to) {
        if (config.isSet(from)) config.set(to, config.get(from));
    }

    private static void sound(YamlConfiguration config, String from, String to, boolean enabled) {
        if (!config.getBoolean(from + ".enabled", enabled)) {
            if (config.isSet(from + ".enabled")) config.set(to, OFF);
            return;
        }
        String key = config.getString(from + ".key", "");
        if (key.isBlank()) return;
        String volume = config.isSet(from + ".volume") ? " " + config.getDouble(from + ".volume") : " 1";
        String pitch = config.isSet(from + ".pitch") ? " " + config.getDouble(from + ".pitch") : "";
        config.set(to, key + volume + pitch);
    }
}
