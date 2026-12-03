package dev.luis.asyncDisplay.interact;

import java.util.List;

public record HoloPage(String name, List<PageLine> lines) {

    public HoloPage {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public int rowCount() {
        return lines.size();
    }

    public boolean hot(int index, int hovered) {
        if (index == hovered) return true;
        if (hovered < 0 || hovered >= lines.size() || index >= lines.size()) return false;
        return lines.get(index).sharesHover(lines.get(hovered));
    }
}
