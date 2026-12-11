package dev.luis.asyncDisplay.menu;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record MenuSpec(Layout layout,
                       int columns,
                       double cellWidth,
                       double cellHeight,
                       double listWidth,
                       double rowHeight,
                       double iconSize,
                       double labelSize,
                       double textSize,
                       double titleSize,
                       double showWithin,
                       double reach,
                       double hoverScale,
                       String hoverGlow,
                       String hoverColor,
                       long hoverMillis,
                       long switchMillis,
                       long cooldownMillis,
                       boolean autoBack,
                       String backText,
                       String buttonBackground,
                       String hoverSound,
                       String clickSound,
                       String pageSound,
                       String start,
                       Map<String, MenuPage> pages) {

    public static final String KEY = "menu";

    public enum Layout {
        GRID,
        LIST
    }

    public enum Kind {
        TEXT,
        ITEM,
        BLOCK
    }

    public enum Action {
        NONE,
        PAGE,
        BACK,
        COMMAND,
        CONSOLE,
        MESSAGE,
        SOUND,
        DIALOG,
        SERVER,
        TELEPORT,
        GIVE;

        public static Action parse(String raw) {
            if (raw == null) return NONE;
            String value = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
            for (Action action : values()) {
                if (action.name().equals(value)) return action;
            }
            return NONE;
        }

        public boolean runs() {
            return this != NONE && this != PAGE && this != BACK;
        }
    }

    public record MenuButton(Kind kind,
                             String item,
                             String block,
                             String label,
                             String hoverLabel,
                             Action action,
                             String value,
                             List<String> also,
                             String condition) {

        public MenuButton {
            item = item == null ? "" : item;
            block = block == null ? "" : block;
            label = label == null ? "" : label;
            hoverLabel = hoverLabel == null ? "" : hoverLabel;
            value = value == null ? "" : value.trim();
            also = also == null ? List.of() : List.copyOf(also);
            condition = condition == null ? "" : condition.trim();
        }

        public boolean conditional() {
            return !condition.isEmpty();
        }

        public boolean clickable() {
            return action != Action.NONE || !also.isEmpty();
        }

        public String command() {
            return action.runs() && !value.isEmpty() ? action.name().toLowerCase(Locale.ROOT) + ":" + value : "";
        }

        public static MenuButton back(String text) {
            return new MenuButton(Kind.TEXT, "", "", text, "", Action.BACK, "", List.of(), "");
        }
    }

    public record MenuPage(String name, String title, List<MenuButton> buttons) {

        public MenuPage {
            title = title == null ? "" : title;
            buttons = buttons == null ? List.of() : List.copyOf(buttons);
        }
    }

    private static final Pattern COLOR_TAG = Pattern.compile(
            "</?(#[0-9a-fA-F]{6}|c:[^>]*|color:[^>]*|colour:[^>]*|gradient[^>]*|rainbow[^>]*|black|dark_blue|dark_green"
                    + "|dark_aqua|dark_red|dark_purple|gold|gray|grey|dark_gray|dark_grey|blue|green|aqua|red"
                    + "|light_purple|yellow|white)>");
    private static final Pattern LEGACY_COLOR = Pattern.compile("[&§](#[0-9a-fA-F]{6}|[0-9a-fA-F])");
    private static final Pattern OBJECT_TAG = Pattern.compile("<(sprite|head):[^>]*>");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    public static MenuSpec read(ConfigurationSection object, ConfigurationSection defaults) {
        ConfigurationSection own = object.getConfigurationSection(KEY);
        ConfigurationSection base = defaults == null ? new MemoryConfiguration() : defaults;
        ConfigurationSection menu = own == null ? new MemoryConfiguration() : own;

        Map<String, MenuPage> pages = new LinkedHashMap<>();
        ConfigurationSection section = menu.getConfigurationSection("pages");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection page = section.getConfigurationSection(key);
                if (page == null) continue;
                String name = key.toLowerCase(Locale.ROOT);
                pages.put(name, new MenuPage(name, page.getString("title", ""), buttons(page.getMapList("buttons"))));
            }
        }
        String start = menu.getString("start", "").trim().toLowerCase(Locale.ROOT);
        if (!pages.containsKey(start)) start = pages.isEmpty() ? "" : pages.keySet().iterator().next();

        return new MenuSpec(
                layout(text(menu, base, "layout", "GRID")),
                (int) clamp(number(menu, base, "columns", 3), 1, 9),
                clamp(number(menu, base, "spacing", 0.7D), 0.1D, 5.0D),
                clamp(number(menu, base, "row-spacing", 0.7D), 0.1D, 5.0D),
                clamp(number(menu, base, "list-width", 1.8D), 0.3D, 8.0D),
                clamp(number(menu, base, "list-row-height", 0.32D), 0.1D, 3.0D),
                clamp(number(menu, base, "icon-size", 0.42D), 0.05D, 3.0D),
                clamp(number(menu, base, "label-size", 0.55D), 0.1D, 4.0D),
                clamp(number(menu, base, "text-size", 0.8D), 0.1D, 4.0D),
                clamp(number(menu, base, "title-size", 1.0D), 0.1D, 4.0D),
                clamp(number(menu, base, "show-within", 0.0D), 0.0D, 128.0D),
                clamp(number(menu, base, "reach", 8.0D), 1.0D, 32.0D),
                clamp(number(menu, base, "hover.scale", 1.15D), 0.5D, 3.0D),
                off(text(menu, base, "hover.glow", "")),
                off(text(menu, base, "hover.color", "")),
                (long) clamp(number(menu, base, "hover.millis", 120), 0, 2000),
                (long) clamp(number(menu, base, "switch-millis", 300), 0, 3000),
                (long) clamp(number(menu, base, "click-cooldown-millis", 300), 0, 10000),
                bool(menu, base, "back.auto", true) && !text(menu, base, "back.text", "").isBlank(),
                text(menu, base, "back.text", ""),
                text(menu, base, "button-background", "transparent"),
                off(text(menu, base, "sounds.hover", "")),
                off(text(menu, base, "sounds.click", "")),
                off(text(menu, base, "sounds.page", "")),
                start,
                pages);
    }

    public MenuPage page(String name) {
        return name == null ? null : pages.get(name.toLowerCase(Locale.ROOT));
    }

    public boolean has(String name) {
        return page(name) != null;
    }

    public boolean empty() {
        return pages.isEmpty();
    }

    public static boolean validPage(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    public static String tint(String raw, String color) {
        if (raw == null || raw.isEmpty() || color == null || color.isBlank()) return raw;
        String bare = LEGACY_COLOR.matcher(COLOR_TAG.matcher(raw).replaceAll("")).replaceAll("");
        String tag = color.trim();
        String open = tag.startsWith("<") ? tag : "<" + tag + ">";
        String untinted = OBJECT_TAG.matcher(bare).replaceAll(match -> Matcher.quoteReplacement(
                "<white>" + match.group() + "</white>" + open));
        return open + untinted;
    }

    private static List<MenuButton> buttons(List<Map<?, ?>> raw) {
        List<MenuButton> buttons = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            Kind kind = kind(string(entry, "kind"));
            Action action = Action.parse(string(entry, "action"));
            String value = string(entry, "value");
            if (action == Action.PAGE) value = value.toLowerCase(Locale.ROOT);
            List<String> also = new ArrayList<>();
            if (entry.get("also") instanceof List<?> lines) {
                for (Object line : lines) {
                    String text = String.valueOf(line).trim();
                    if (!text.isEmpty()) also.add(text);
                }
            }
            String label = string(entry, "label");
            if (label.isEmpty()) label = string(entry, "text");
            buttons.add(new MenuButton(kind, string(entry, "item"), string(entry, "block"), label,
                    string(entry, "hover-label"), action, value, also, string(entry, "if")));
        }
        return buttons;
    }

    private static Kind kind(String raw) {
        String value = raw.trim().toUpperCase(Locale.ROOT);
        for (Kind kind : Kind.values()) {
            if (kind.name().equals(value)) return kind;
        }
        return Kind.TEXT;
    }

    private static Layout layout(String raw) {
        return raw.trim().equalsIgnoreCase(Layout.LIST.name()) ? Layout.LIST : Layout.GRID;
    }

    private static String string(Map<?, ?> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private static String text(ConfigurationSection own, ConfigurationSection base, String key, String fallback) {
        return own.isSet(key) ? own.getString(key, fallback) : base.getString(key, fallback);
    }

    private static double number(ConfigurationSection own, ConfigurationSection base, String key, double fallback) {
        double value = own.isSet(key) ? own.getDouble(key, fallback) : base.getDouble(key, fallback);
        return Double.isFinite(value) ? value : fallback;
    }

    private static boolean bool(ConfigurationSection own, ConfigurationSection base, String key, boolean fallback) {
        return own.isSet(key) ? own.getBoolean(key, fallback) : base.getBoolean(key, fallback);
    }

    private static String off(String raw) {
        String value = raw == null ? "" : raw.trim();
        return value.equalsIgnoreCase("none") || value.equalsIgnoreCase("off") ? "" : value;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
