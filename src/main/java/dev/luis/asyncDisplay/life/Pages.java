package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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

    private final List<List<String>> pages;
    private final List<List<String>> bedrockPages;
    private final List<Long> shownMillis;
    private final List<String> commands;
    private final long everyMillis;
    private final boolean click;
    private final int barRow;

    private Pages(List<List<String>> pages, List<List<String>> bedrockPages, List<Long> shownMillis,
                  List<String> commands, long everyMillis, boolean click, int barRow) {
        this.pages = pages;
        this.bedrockPages = bedrockPages;
        this.shownMillis = shownMillis;
        this.commands = commands;
        this.everyMillis = everyMillis;
        this.click = click || barRow >= 0;
        this.barRow = barRow;
    }

    public static Pages read(ConfigurationSection root) {
        if (root == null || !(root.getList(KEY) instanceof List<?> raw) || raw.isEmpty()) return null;
        List<List<String>> blocks = new ArrayList<>();
        List<Long> shown = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        List<String> icons = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        PageBar.Style style = PageBar.style();
        for (Object block : raw) {
            List<String> lines = new ArrayList<>();
            long millis = 0L;
            String command = null;
            String icon = style.icon();
            String color = style.color();
            if (block instanceof Map<?, ?> map) {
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
            shown.add(Math.max(0L, millis));
            commands.add(command);
            icons.add(icon);
            colors.add(color);
        }
        int total = blocks.size();
        boolean mentioned = blocks.stream().anyMatch(lines -> PageBar.row(lines) >= 0);
        boolean bar = root.isBoolean(PageBar.KEY) ? root.getBoolean(PageBar.KEY) : mentioned;
        int symbols = PageBar.symbols(root.get(PageBar.SYMBOLS));
        int barRow = -1;
        List<List<String>> filled = new ArrayList<>(total);
        List<List<String>> bedrock = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            List<String> lines = new ArrayList<>(blocks.get(i));
            if (bar && !mentioned) lines.add(PageBar.TOKEN);
            if (bar) barRow = Math.max(barRow, PageBar.row(lines));
            filled.add(fill(lines, i, total, bar ? PageBar.render(i, icons, colors, symbols, false) : "",
                    root.isBoolean(PageBar.KEY) && !bar));
            bedrock.add(fill(lines, i, total, bar ? PageBar.render(i, icons, colors, symbols, true) : "",
                    root.isBoolean(PageBar.KEY) && !bar));
        }
        return new Pages(List.copyOf(filled), List.copyOf(bedrock), List.copyOf(shown),
                Collections.unmodifiableList(commands),
                (long) (Math.max(0.0D, root.getDouble(EVERY, 0.0D)) * MILLIS), root.getBoolean(CLICK, true),
                bar ? barRow : -1);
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

    public int barRow() {
        return barRow;
    }

    public long everyMillis() {
        return everyMillis;
    }

    public boolean click() {
        return click;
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
