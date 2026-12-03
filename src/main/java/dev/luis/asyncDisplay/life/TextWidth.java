package dev.luis.asyncDisplay.life;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TextWidth {

    public static final int GLYPH = 6;
    private static final int OBJECT = 9;

    private TextWidth() {
    }

    public static List<Integer> lines(Component text, Map<Integer, Integer> glyphs) {
        List<Integer> lines = new ArrayList<>();
        lines.add(0);
        walk(text, false, glyphs, lines);
        return lines;
    }

    public static int rows(Component text, Map<Integer, Integer> glyphs, int limit) {
        int width = Math.max(1, limit);
        int used = 0;
        for (int pixels : lines(text, glyphs)) used += Math.max(1, (pixels + width - 1) / width);
        return used;
    }

    private static void walk(Component component, boolean inherited, Map<Integer, Integer> glyphs,
                             List<Integer> lines) {
        TextDecoration.State state = component.decoration(TextDecoration.BOLD);
        boolean bold = state == TextDecoration.State.NOT_SET ? inherited : state == TextDecoration.State.TRUE;
        if (component instanceof TextComponent literal) {
            literal.content().codePoints().forEach(code -> {
                if (code == '\n') {
                    lines.add(0);
                    return;
                }
                int last = lines.size() - 1;
                lines.set(last, lines.get(last) + glyphs.getOrDefault(code, GLYPH) + (bold ? 1 : 0));
            });
        } else if (component instanceof ObjectComponent) {
            int last = lines.size() - 1;
            lines.set(last, lines.get(last) + OBJECT);
        }
        for (Component child : component.children()) walk(child, bold, glyphs, lines);
    }
}
