package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Groups;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

public final class ObjectList {

    public enum Sort {
        DISTANCE, NAME, CHANGED;

        public Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public static Sort parse(String raw) {
            for (Sort sort : values()) {
                if (sort.name().equalsIgnoreCase(raw)) return sort;
            }
            return DISTANCE;
        }
    }

    public record View(ObjectType type, boolean world, boolean nearby, String search, Sort sort, int page) {

        public static View start(Sort sort) {
            return new View(null, false, false, "", sort, 0);
        }

        public View type(ObjectType next) {
            return new View(next, world, nearby, search, sort, 0);
        }

        public View world(boolean next) {
            return next == world ? this : new View(type, next, nearby, search, sort, 0);
        }

        public View browse(ObjectType nextType, boolean nextNearby, String nextSearch) {
            return new View(nextType, world, nextNearby, nextSearch, sort, 0);
        }

        public View search(String next) {
            return next.equals(search) ? this : new View(type, world, nearby, next, sort, 0);
        }

        public View nextSort() {
            return new View(type, world, nearby, search, sort.next(), 0);
        }

        public View page(int next) {
            return new View(type, world, nearby, search, sort, next);
        }

        public String key() {
            return type + "|" + world + "|" + nearby + "|" + search;
        }

        public View resume(Map<String, Integer> pages) {
            return page(pages.getOrDefault(key(), 0));
        }
    }

    public record Slice<T>(List<T> entries, int page, int pages) {
    }

    public record Row(String group, DisplayObject object, int count, boolean open, List<DisplayObject> members) {

        public boolean header() {
            return object == null;
        }
    }

    public static final String FAVORITES = "*";

    public record Query(ObjectType type, String search, int page) {
    }

    public static final List<String> HOME =
            List.of("holograms", "npcs", "models", "nearby", "search", "create", "mode", "editor");

    public static final String GROUP_TOKEN = "group:";
    public static final String TYPE_TOKEN = "type:";

    private static final Pattern MARKUP = Pattern.compile("<[^<>]*>|[&\u00a7](#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])");

    private ObjectList() {
    }

    public static double distance(DisplayObject object, Position viewer) {
        Position at = object.position();
        if (viewer == null || !viewer.world().equals(at.world())) return Double.POSITIVE_INFINITY;
        double x = at.x() - viewer.x();
        double y = at.y() - viewer.y();
        double z = at.z() - viewer.z();
        return Math.sqrt(x * x + y * y + z * z);
    }

    public static List<DisplayObject> scoped(Collection<DisplayObject> objects, View view, Position viewer,
                                             double radius) {
        String needle = view.search().trim().toLowerCase(Locale.ROOT);
        return objects.stream()
                .filter(object -> !view.world() || viewer == null || viewer.world().equals(object.position().world()))
                .filter(object -> !view.nearby() || viewer == null || distance(object, viewer) <= radius)
                .filter(object -> needle.isEmpty() || matches(object, needle))
                .toList();
    }

    public static Map<ObjectType, Integer> counts(List<DisplayObject> scoped) {
        Map<ObjectType, Integer> counts = new EnumMap<>(ObjectType.class);
        for (DisplayObject object : scoped) counts.merge(object.type(), 1, Integer::sum);
        return counts;
    }

    public static List<DisplayObject> arrange(List<DisplayObject> scoped, View view, Position viewer,
                                              ToLongFunction<String> changed) {
        Comparator<DisplayObject> name = Comparator.comparing(DisplayObject::name);
        Comparator<DisplayObject> order = switch (view.sort()) {
            case NAME -> name;
            case DISTANCE -> Comparator.<DisplayObject>comparingDouble(object -> distance(object, viewer))
                    .thenComparing(name);
            case CHANGED -> Comparator.<DisplayObject>comparingLong(object -> changed.applyAsLong(object.name()))
                    .reversed().thenComparing(name);
        };
        return scoped.stream()
                .filter(object -> view.type() == null || object.type() == view.type())
                .sorted(order)
                .toList();
    }

    public static boolean open(String group, Set<String> toggled) {
        return (group.isEmpty() || group.equals(FAVORITES)) != toggled.contains(group);
    }

    public static List<Row> rows(List<DisplayObject> arranged, Set<String> favorites, Set<String> toggled,
                                 boolean flat) {
        List<DisplayObject> starred = arranged.stream().filter(object -> favorites.contains(object.name())).toList();
        Map<String, List<DisplayObject>> groups = new TreeMap<>();
        List<DisplayObject> loose = new ArrayList<>();
        for (DisplayObject object : arranged) {
            String group = Groups.of(object.config());
            if (group.isEmpty()) loose.add(object);
            else groups.computeIfAbsent(group, key -> new ArrayList<>()).add(object);
        }
        List<Row> rows = new ArrayList<>();
        if (flat || groups.isEmpty()) {
            starred.forEach(object -> rows.add(new Row("", object, 0, true, List.of())));
            arranged.stream().filter(object -> !favorites.contains(object.name()))
                    .forEach(object -> rows.add(new Row("", object, 0, true, List.of())));
            return rows;
        }
        section(rows, FAVORITES, starred, toggled);
        groups.forEach((group, members) -> section(rows, group, members, toggled));
        section(rows, "", loose, toggled);
        return rows;
    }

    private static void section(List<Row> rows, String group, List<DisplayObject> members, Set<String> toggled) {
        if (members.isEmpty()) return;
        boolean open = open(group, toggled);
        rows.add(new Row(group, null, members.size(), open, List.copyOf(members)));
        if (open) members.forEach(object -> rows.add(new Row(group, object, 0, true, List.of())));
    }

    public static <T> Slice<T> slice(List<T> arranged, int page, int size) {
        int step = Math.max(1, size);
        int pages = Math.max(1, (arranged.size() + step - 1) / step);
        int current = Math.max(0, Math.min(pages - 1, page));
        return new Slice<>(arranged.subList(Math.min(arranged.size(), current * step),
                Math.min(arranged.size(), (current + 1) * step)), current, pages);
    }

    public static List<String> controls(int page, int pages) {
        List<String> controls = new ArrayList<>();
        if (page > 0) controls.add("previous");
        if (page < pages - 1) controls.add("next");
        controls.add("sort");
        controls.add("search");
        return controls;
    }

    public static List<String> controls(int page, int pages, boolean empty) {
        return empty ? List.of("search") : controls(page, pages);
    }

    public static String empty(View view, double radius, UnaryOperator<String> raw) {
        String text;
        if (!view.search().isEmpty()) {
            text = Messages.fill(raw.apply("dialog.browse.no-match"), "search", StateLine.escape(view.search()));
        } else if (view.nearby()) {
            text = Messages.fill(raw.apply("dialog.browse.nothing-near"), "radius", String.valueOf(Math.round(radius)));
        } else {
            return null;
        }
        return view.world() ? text + raw.apply("dialog.browse.separator") + raw.apply("dialog.browse.world") : text;
    }

    public static String filter(View view, UnaryOperator<String> raw) {
        List<String> parts = new ArrayList<>();
        if (view.type() != null) {
            parts.add(raw.apply("dialog.button.filter" + view.type().name().toLowerCase(Locale.ROOT) + "s"));
        }
        if (view.nearby()) parts.add(raw.apply("dialog.button.nearby"));
        if (!view.search().isEmpty()) {
            parts.add(Messages.fill(raw.apply("dialog.browse.search"), "search", StateLine.escape(view.search())));
        }
        if (parts.isEmpty()) parts.add(raw.apply("dialog.browse.all"));
        return String.join(raw.apply("dialog.browse.separator"), parts);
    }

    public static String header(View view, Slice<?> slice, UnaryOperator<String> raw) {
        List<String> parts = new ArrayList<>();
        parts.add(filter(view, raw));
        if (view.world()) parts.add(raw.apply("dialog.browse.world"));
        parts.add(slice.entries().isEmpty() ? raw.apply("dialog.browse.empty")
                : raw.apply("dialog.browse.order." + view.sort().name().toLowerCase(Locale.ROOT)));
        parts.add(Messages.fill(raw.apply("dialog.browse.page"),
                "page", String.valueOf(slice.page() + 1), "pages", String.valueOf(slice.pages())));
        return String.join(raw.apply("dialog.browse.separator"), parts);
    }

    public static String shorten(String text, int max) {
        if (text.length() <= max) return text;
        int keep = Math.max(2, max - 1);
        int tail = keep / 2;
        return text.substring(0, keep - tail) + "\u2026" + text.substring(text.length() - tail);
    }

    public static ObjectType type(String raw) {
        String wanted = raw.toUpperCase(Locale.ROOT);
        for (ObjectType type : ObjectType.values()) {
            if (wanted.equals(type.name()) || wanted.equals(type.name() + "S")) return type;
        }
        return null;
    }

    public static Query query(String[] args) {
        int from = 0;
        int to = args.length;
        ObjectType type = null;
        if (to > 0 && (type(args[0]) != null || args[0].equalsIgnoreCase("all"))) {
            type = type(args[0]);
            from = 1;
        }
        int page = 0;
        if (to > from && args[to - 1].matches("\\d{1,6}")) page = Math.max(0, Integer.parseInt(args[--to]) - 1);
        return new Query(type, String.join(" ", Arrays.copyOfRange(args, from, to)), page);
    }

    private static boolean matches(DisplayObject object, String needle) {
        YamlConfiguration config = object.config();
        if (object.name().contains(needle) || contains(config, false, needle)) return true;
        String group = Groups.of(config);
        for (String token : needle.split("\\s+")) {
            if (!token.isEmpty() && !matches(object, config, group, token)) return false;
        }
        return true;
    }

    private static boolean matches(DisplayObject object, YamlConfiguration config, String group, String token) {
        if (token.startsWith(GROUP_TOKEN)) {
            String wanted = Groups.clean(token.substring(GROUP_TOKEN.length()));
            return token.equals(GROUP_TOKEN) || wanted.isEmpty() ? group.isEmpty() : group.equals(wanted);
        }
        String kind = object.type() == ObjectType.HOLOGRAM
                ? config.getString("content", "TEXT").toLowerCase(Locale.ROOT) : "";
        if (token.startsWith(TYPE_TOKEN)) {
            String wanted = token.substring(TYPE_TOKEN.length());
            return object.type() == type(wanted) || !kind.isEmpty() && kind.equals(wanted);
        }
        return object.name().contains(token) || group.contains(token) || object.type() == type(token)
                || kind.equals(token) || contains(config, false, token);
    }

    private static boolean contains(Object value, boolean shown, String needle) {
        if (value instanceof ConfigurationSection section) {
            return section.getValues(false).entrySet().stream().anyMatch(entry ->
                    contains(entry.getValue(), shown || visible(entry.getKey()), needle));
        }
        if (value instanceof Map<?, ?> map) {
            return map.entrySet().stream().anyMatch(entry ->
                    contains(entry.getValue(), shown || visible(String.valueOf(entry.getKey())), needle));
        }
        if (value instanceof List<?> list) {
            if (shown && plain(String.join(" ", list.stream().map(String::valueOf).toList())).contains(needle)) {
                return true;
            }
            return list.stream().anyMatch(element -> contains(element, shown, needle));
        }
        return shown && value instanceof String text && plain(text).contains(needle);
    }

    private static boolean visible(String key) {
        return key.equals("text") || key.equals("name") || key.equals("frames");
    }

    private static String plain(String raw) {
        return MARKUP.matcher(raw).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
