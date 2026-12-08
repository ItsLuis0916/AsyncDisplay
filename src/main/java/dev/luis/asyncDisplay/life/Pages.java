package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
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
    private final List<Long> shownMillis;
    private final List<String> commands;
    private final long everyMillis;
    private final boolean click;

    private Pages(List<List<String>> pages, List<Long> shownMillis, List<String> commands, long everyMillis,
                  boolean click) {
        this.pages = pages;
        this.shownMillis = shownMillis;
        this.commands = commands;
        this.everyMillis = everyMillis;
        this.click = click;
    }

    public static Pages read(ConfigurationSection root) {
        if (root == null || !(root.getList(KEY) instanceof List<?> raw) || raw.isEmpty()) return null;
        List<List<String>> blocks = new ArrayList<>();
        List<Long> shown = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        for (Object block : raw) {
            List<String> lines = new ArrayList<>();
            long millis = 0L;
            String command = null;
            if (block instanceof Map<?, ?> map) {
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
        }
        int total = blocks.size();
        List<List<String>> filled = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            List<String> page = new ArrayList<>();
            for (String line : blocks.get(i)) {
                page.add(line.replace(PAGE, String.valueOf(i + 1)).replace(COUNT, String.valueOf(total)));
            }
            filled.add(List.copyOf(page));
        }
        return new Pages(List.copyOf(filled), List.copyOf(shown), Collections.unmodifiableList(commands),
                (long) (Math.max(0.0D, root.getDouble(EVERY, 0.0D)) * MILLIS), root.getBoolean(CLICK, true));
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

    public int next(int index) {
        return Math.floorMod(index + 1, pages.size());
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
