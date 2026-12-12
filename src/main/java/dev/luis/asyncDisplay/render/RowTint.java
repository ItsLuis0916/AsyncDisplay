package dev.luis.asyncDisplay.render;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;

import java.util.ArrayList;
import java.util.List;

final class RowTint {

    private RowTint() {
    }

    static Component tint(Component text, int line, TextColor color) {
        List<Component> pieces = new ArrayList<>();
        walk(text, Style.empty(), new int[1], line, color, pieces);
        return Component.text().append(pieces).build();
    }

    private static void walk(Component node, Style inherited, int[] at, int line, TextColor color,
                             List<Component> out) {
        Style style = inherited.merge(node.style());
        if (node instanceof TextComponent text) {
            String content = text.content();
            int from = 0;
            while (from < content.length()) {
                int end = content.indexOf('\n', from);
                String part = content.substring(from, end < 0 ? content.length() : end);
                if (!part.isEmpty()) {
                    out.add(Component.text(part, at[0] == line ? style.color(color) : style));
                }
                if (end < 0) break;
                out.add(Component.newline());
                at[0]++;
                from = end + 1;
            }
        } else {
            out.add(node.children(List.of()).style(at[0] == line ? style.color(color) : style));
        }
        for (Component child : node.children()) walk(child, style, at, line, color, out);
    }
}
