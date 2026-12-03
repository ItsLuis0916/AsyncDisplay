package dev.luis.asyncDisplay.interact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;

public record BlockLayout(String text, List<Integer> tops) {

    public static BlockLayout of(HoloPage page, int hovered, ToIntFunction<String> height) {
        int count = page.lines().stream().mapToInt(line -> line.line() + 1).max().orElse(0);
        List<String> slots = new ArrayList<>(Collections.nCopies(count, ""));
        for (int index = 0; index < page.rowCount(); index++) {
            PageLine line = page.lines().get(index);
            slots.set(line.line(), slots.get(line.line()) + line.textFor(page.hot(index, hovered)));
        }
        List<Integer> tops = new ArrayList<>(count + 1);
        tops.add(0);
        for (String slot : slots) tops.add(tops.getLast() + height.applyAsInt(slot));
        return new BlockLayout(String.join("\n", slots), tops);
    }

    public int rows() {
        return Math.max(1, tops.getLast());
    }

    public int top(int line) {
        return tops.get(line);
    }

    public int span(int line) {
        return tops.get(line + 1) - tops.get(line);
    }
}
