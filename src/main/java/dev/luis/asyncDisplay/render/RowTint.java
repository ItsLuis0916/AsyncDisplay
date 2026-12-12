package dev.luis.asyncDisplay.render;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class RowTint {

    record Mark(TextColor color, boolean bold, String prefix, String suffix) {

        Mark {
            prefix = prefix == null ? "" : prefix;
            suffix = suffix == null ? "" : suffix;
        }

        static Mark color(TextColor color) {
            return new Mark(color, false, "", "");
        }
    }

    private RowTint() {
    }

    static Component tint(Component text, int line, TextColor color) {
        return tint(text, line, Mark.color(color));
    }

    static Component tint(Component text, int line, Mark mark) {
        List<Component> pieces = new ArrayList<>();
        int[] at = new int[1];
        boolean[] opened = new boolean[1];
        walk(text, Style.empty(), at, opened, line, mark, pieces);
        if (opened[0] && at[0] == line) close(pieces, mark);
        return Component.text().append(pieces).build();
    }

    static List<Component> lines(Component text) {
        List<Component> result = new ArrayList<>();
        List<Component> current = new ArrayList<>();
        for (Component piece : tint(text, -1, Mark.color(null)).children()) {
            if (piece instanceof TextComponent part && part.content().equals("\n")) {
                result.add(Component.text().append(current).build());
                current = new ArrayList<>();
            } else {
                current.add(piece);
            }
        }
        result.add(Component.text().append(current).build());
        return result;
    }

    static Component blank(Component text, Set<Integer> lines) {
        List<Component> pieces = new ArrayList<>();
        int line = 0;
        boolean emptied = false;
        for (Component piece : tint(text, -1, Mark.color(null)).children()) {
            boolean breaks = piece instanceof TextComponent part && part.content().equals("\n");
            if (breaks) {
                line++;
                emptied = false;
                pieces.add(piece);
            } else if (!lines.contains(line)) {
                pieces.add(piece);
            } else if (!emptied) {
                pieces.add(Component.text(" "));
                emptied = true;
            }
        }
        return Component.text().append(pieces).build();
    }

    private static Style marked(Style style, Mark mark) {
        Style lit = style.color(mark.color());
        return mark.bold() ? lit.decoration(TextDecoration.BOLD, true) : lit;
    }

    private static void open(List<Component> out, boolean[] opened, Mark mark) {
        if (opened[0]) return;
        opened[0] = true;
        if (!mark.prefix().isEmpty()) out.add(Component.text(mark.prefix(), Style.style(mark.color())));
    }

    private static void close(List<Component> out, Mark mark) {
        if (!mark.suffix().isEmpty()) out.add(Component.text(mark.suffix(), Style.style(mark.color())));
    }

    private static void walk(Component node, Style inherited, int[] at, boolean[] opened, int line, Mark mark,
                             List<Component> out) {
        Style style = inherited.merge(node.style());
        if (node instanceof TextComponent text) {
            String content = text.content();
            int from = 0;
            while (from < content.length()) {
                int end = content.indexOf('\n', from);
                String part = content.substring(from, end < 0 ? content.length() : end);
                if (!part.isEmpty()) {
                    if (at[0] == line) open(out, opened, mark);
                    out.add(Component.text(part, at[0] == line ? marked(style, mark) : style));
                }
                if (end < 0) break;
                if (at[0] == line && opened[0]) close(out, mark);
                out.add(Component.newline());
                at[0]++;
                from = end + 1;
            }
        } else {
            if (at[0] == line) open(out, opened, mark);
            out.add(node.children(List.of()).style(at[0] == line ? marked(style, mark) : style));
        }
        for (Component child : node.children()) walk(child, style, at, opened, line, mark, out);
    }
}
