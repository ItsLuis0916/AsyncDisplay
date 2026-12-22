package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.profile.RowTargets;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Pages {

    public static final String KEY = "pages";
    public static final String EVERY = "page-every-seconds";
    public static final String CLICK = "page-click";
    public static final String SECONDS = "seconds";
    public static final String CLICK_COMMAND = "click-command";
    private static final String PAGE = "{page}";
    private static final String COUNT = "{pages}";
    private static final long MILLIS = 1000L;
    private static final String TEXT = "text";
    private static final String NEXT = "next";
    private static final String PREVIOUS = "previous";
    private static final String FIRST = "first";

    private final List<List<String>> pages;
    private final List<List<String>> bedrockPages;
    private final List<Long> shownMillis;
    private final List<String> commands;
    private final long everyMillis;
    private final boolean click;
    private final int barRow;
    private final List<String> icons;
    private final List<String> colors;
    private final List<String> titles;
    private final List<String> bars;
    private final List<Integer> rowsBelow;
    private final PageBar.Buttons buttons;
    private final List<RowTargets> targets;
    private final boolean plain;

    private Pages(List<List<String>> pages, List<List<String>> bedrockPages, List<Long> shownMillis,
                  List<String> commands, long everyMillis, boolean click, int barRow, List<String> icons,
                  List<String> colors, List<String> titles, List<String> bars, List<Integer> rowsBelow,
                  PageBar.Buttons buttons, List<RowTargets> targets, boolean plain) {
        this.targets = targets;
        this.plain = plain;
        this.pages = pages;
        this.bedrockPages = bedrockPages;
        this.shownMillis = shownMillis;
        this.commands = commands;
        this.everyMillis = everyMillis;
        this.click = click || barRow >= 0;
        this.barRow = barRow;
        this.icons = icons;
        this.colors = colors;
        this.titles = titles;
        this.bars = bars;
        this.rowsBelow = rowsBelow;
        this.buttons = buttons;
    }

    public static Pages single(ConfigurationSection root) {
        if (root == null || RowTargets.read(root.get(RowTargets.KEY)).isEmpty()) return null;
        List<String> text = root.getStringList(TEXT);
        if (text.isEmpty()) return null;
        return read(root, List.of(Map.of(TEXT, text, RowTargets.KEY, root.get(RowTargets.KEY))), true);
    }

    public static Pages read(ConfigurationSection root) {
        if (root == null || !(root.getList(KEY) instanceof List<?> raw) || raw.isEmpty()) return null;
        return read(root, raw, false);
    }

    private static Pages read(ConfigurationSection root, List<?> raw, boolean plain) {
        List<List<String>> blocks = new ArrayList<>();
        List<Long> shown = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        List<String> icons = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<RowTargets> targets = new ArrayList<>();
        PageBar.Style style = PageBar.style();
        for (Object block : raw) {
            List<String> lines = new ArrayList<>();
            long millis = 0L;
            String command = null;
            String icon = style.icon();
            String color = style.color();
            String title = null;
            RowTargets rows = RowTargets.NONE;
            if (block instanceof Map<?, ?> map) {
                rows = RowTargets.read(map.get(RowTargets.KEY));
                if (map.get(PageBar.TITLE) != null) title = String.valueOf(map.get(PageBar.TITLE)).trim();
                icon = PageBar.symbol(map.get(PageBar.ICON) == null ? null : String.valueOf(map.get(PageBar.ICON)), icon);
                color = PageBar.color(map.get(PageBar.COLOR) == null ? null : String.valueOf(map.get(PageBar.COLOR)),
                        color);
                if (map.get(SECONDS) instanceof Number seconds) millis = (long) (seconds.doubleValue() * MILLIS);
                if (map.get(CLICK_COMMAND) != null) command = String.valueOf(map.get(CLICK_COMMAND));
                block = map.get(TEXT);
            }
            if (block instanceof List<?> list) {
                for (Object line : list) lines.add(line == null ? "" : String.valueOf(line));
            } else if (block != null) {
                lines.add(String.valueOf(block));
            }
            blocks.add(lines);
            targets.add(rows);
            shown.add(Math.max(0L, millis));
            commands.add(command);
            icons.add(icon);
            colors.add(color);
            titles.add(title == null || title.isEmpty() ? title(lines, icon) : title);
        }
        int total = blocks.size();
        boolean mentioned = blocks.stream().anyMatch(lines -> PageBar.row(lines) >= 0);
        boolean bar = root.isBoolean(PageBar.KEY) ? root.getBoolean(PageBar.KEY) : mentioned;
        int symbols = PageBar.symbols(root.get(PageBar.SYMBOLS));
        PageBar.Buttons buttons = PageBar.Buttons.read(root, PageBar.BUTTON + ".", style.buttons());
        int barRow = -1;
        List<List<String>> filled = new ArrayList<>(total);
        List<List<String>> bedrock = new ArrayList<>(total);
        List<String> bars = new ArrayList<>(total);
        List<Integer> below = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            String line = bar ? PageBar.render(i, icons, colors, symbols, false) : "";
            bars.add(line);
            List<String> lines = new ArrayList<>(blocks.get(i));
            if (bar && !mentioned) lines.add(PageBar.TOKEN);
            int row = bar ? PageBar.row(lines) : -1;
            if (bar) barRow = Math.max(barRow, row);
            below.add(row < 0 ? 0 : lines.size() - 1 - row);
            filled.add(fill(lines, i, total, line,
                    root.isBoolean(PageBar.KEY) && !bar));
            String flat = bar ? PageBar.render(i, icons, colors, symbols, true, buttons.color()) : "";
            bedrock.add(fill(lines, i, total, flat, root.isBoolean(PageBar.KEY) && !bar));
        }
        return new Pages(List.copyOf(filled), List.copyOf(bedrock), List.copyOf(shown),
                Collections.unmodifiableList(commands),
                (long) (Math.max(0.0D, root.getDouble(EVERY, 0.0D)) * MILLIS), root.getBoolean(CLICK, true),
                bar ? barRow : -1, List.copyOf(icons), List.copyOf(colors), List.copyOf(titles), List.copyOf(bars),
                List.copyOf(below), buttons, List.copyOf(targets), plain);
    }

    public RowTargets targets(int index) {
        return targets.get(Math.floorMod(index, targets.size()));
    }

    public boolean hasTargets() {
        return targets.stream().anyMatch(rows -> !rows.isEmpty());
    }

    public boolean plain() {
        return plain;
    }

    static String title(List<String> lines, String icon) {
        if (lines.isEmpty()) return "";
        String plain = TextFormat.plain(TextFormat.mini(lines.getFirst())).trim();
        String bare = plain.replace(icon, "").trim();
        return (bare.isEmpty() ? plain : bare).replace("<", "\\<");
    }

    private static List<String> fill(List<String> lines, int index, int total, String bar, boolean drop) {
        List<String> page = new ArrayList<>(lines.size());
        for (String line : lines) {
            if (drop && line.trim().equals(PageBar.TOKEN)) continue;
            String text = bar.isEmpty() ? line : TextFormat.mini(line);
            page.add(text.replace(PAGE, String.valueOf(index + 1)).replace(COUNT, String.valueOf(total))
                    .replace(PageBar.TOKEN, bar));
        }
        return List.copyOf(page);
    }

    public boolean moves(TextEffect fallback) {
        for (List<String> page : pages) {
            for (String line : page) {
                if (TextEffect.moves(line, fallback)) return true;
            }
        }
        return false;
    }

    public int size() {
        return pages.size();
    }

    public List<String> page(int index) {
        return pages.get(Math.floorMod(index, pages.size()));
    }

    public List<String> page(int index, boolean bedrock) {
        return (bedrock ? bedrockPages : pages).get(Math.floorMod(index, pages.size()));
    }

    public int next(int index) {
        return Math.floorMod(index + 1, pages.size());
    }

    public int previous(int index) {
        return Math.floorMod(index - 1, pages.size());
    }

    public static int target(String value, int current, int size) {
        if (size <= 0) return -1;
        String wanted = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        switch (wanted) {
            case "", NEXT -> {
                return Math.floorMod(current + 1, size);
            }
            case PREVIOUS -> {
                return Math.floorMod(current - 1, size);
            }
            case FIRST -> {
                return 0;
            }
            default -> {
                try {
                    int page = (int) Double.parseDouble(wanted);
                    return page >= 1 && page <= size ? page - 1 : -1;
                } catch (NumberFormatException exception) {
                    return -1;
                }
            }
        }
    }

    public static int side(String value, int current, int target) {
        String wanted = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty() || wanted.equals(NEXT)) return 1;
        if (wanted.equals(PREVIOUS)) return -1;
        return target >= current ? 1 : -1;
    }

    public int barRow() {
        return barRow;
    }

    public int below(int index) {
        return barRow < 0 ? -1 : rowsBelow.get(Math.floorMod(index, rowsBelow.size()));
    }

    public String icon(int index) {
        return icons.get(Math.floorMod(index, icons.size()));
    }

    public String color(int index) {
        return colors.get(Math.floorMod(index, colors.size()));
    }

    public String title(int index) {
        return titles.get(Math.floorMod(index, titles.size()));
    }

    public String bar(int index) {
        return bars.get(Math.floorMod(index, bars.size()));
    }

    public PageBar.Buttons buttons() {
        return buttons;
    }

    public long everyMillis() {
        return everyMillis;
    }

    public boolean click() {
        return click;
    }

    public boolean clickable() {
        return click && (size() > 1 || hasTargets());
    }

    public boolean turnsByItself() {
        return everyMillis > 0L || shownMillis.stream().anyMatch(millis -> millis > 0L);
    }

    public List<Frame> frames() {
        List<Frame> frames = new ArrayList<>(pages.size());
        long fallback = everyMillis > 0L ? everyMillis
                : shownMillis.stream().filter(millis -> millis > 0L).findFirst().orElse(0L);
        for (int i = 0; i < pages.size(); i++) {
            long millis = shownMillis.get(i) > 0L ? shownMillis.get(i) : fallback;
            frames.add(new Frame(pages.get(i), millis, commands.get(i)));
        }
        return frames;
    }
}
