package dev.luis.asyncDisplay.animation;

import java.util.List;

public record Frame(List<String> lines, long durationMillis, String clickCommand) {

    public Frame {
        lines = lines == null ? List.of() : List.copyOf(lines);
        if (durationMillis < 50L) durationMillis = 50L;
    }

    public Frame(List<String> lines, long durationMillis) {
        this(lines, durationMillis, null);
    }

    public boolean hasClickCommand() {
        return clickCommand != null && !clickCommand.isBlank();
    }
}
