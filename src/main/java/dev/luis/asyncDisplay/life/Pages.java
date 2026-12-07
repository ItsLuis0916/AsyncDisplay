package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.animation.TextEffect;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

public final class Pages {

    public static final String KEY = "pages";
    public static final String EVERY = "page-every-seconds";
    private static final String PAGE = "{page}";
    private static final String COUNT = "{pages}";
    private static final long MILLIS = 1000L;
    private static final String TEXT = "text";

    private final List<List<String>> pages;
    private final long everyMillis;

    private Pages(List<List<String>> pages, long everyMillis) {
        this.pages = pages;
        this.everyMillis = everyMillis;
    }

    public static Pages read(ConfigurationSection root) {
        if (root == null || !(root.getList(KEY) instanceof List<?> raw) || raw.isEmpty()) return null;
        List<List<String>> blocks = new ArrayList<>();
        for (Object block : raw) {
            List<String> lines = new ArrayList<>();
            if (block instanceof java.util.Map<?, ?> map) block = map.get(TEXT);
            if (block instanceof List<?> list) {
                for (Object line : list) lines.add(line == null ? "" : String.valueOf(line));
            } else if (block != null) {
                lines.add(String.valueOf(block));
            }
            blocks.add(lines);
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
        return new Pages(List.copyOf(filled), (long) (Math.max(0.0D, root.getDouble(EVERY, 0.0D)) * MILLIS));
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
}
