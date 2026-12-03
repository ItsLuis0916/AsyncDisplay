package dev.luis.asyncDisplay.interact;

import java.util.List;

public record HoloPage(String name, List<PageLine> lines) {

    public HoloPage {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public int rowCount() {
        return lines.size();
    }
}
