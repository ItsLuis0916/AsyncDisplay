package dev.luis.asyncDisplay.editor;

import java.util.Locale;

public enum EditorTool {
    MOVE, ROTATE, SCALE, CREATE, EDIT, DELETE, UNDO, GRID, EXIT;

    public enum Action {
        NONE, GRAB_MOVE, GRAB_ROTATE, GRAB_SCALE, PLACE, CENTER, CREATE, CLONE, EDIT, DELETE, UNDO, REDO, SNAP,
        SETTINGS, WAYPOINT, EXIT, SELECT, SELECTION
    }

    public int slot() {
        return ordinal();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static EditorTool parse(String id) {
        for (EditorTool tool : values()) {
            if (tool.id().equals(id)) return tool;
        }
        return null;
    }

    public Action action(boolean right, boolean sneak, boolean grabbed) {
        if (this == EXIT) return Action.EXIT;
        if (grabbed) {
            if (!right) return Action.PLACE;
            return this == MOVE && sneak ? Action.CENTER : Action.NONE;
        }
        if (this == UNDO) return right ? Action.UNDO : Action.REDO;
        if (!right) return this == EDIT && sneak ? Action.SELECTION : Action.WAYPOINT;
        return switch (this) {
            case MOVE -> sneak ? Action.CENTER : Action.GRAB_MOVE;
            case ROTATE -> Action.GRAB_ROTATE;
            case SCALE -> Action.GRAB_SCALE;
            case CREATE -> sneak ? Action.CLONE : Action.CREATE;
            case EDIT -> sneak ? Action.SELECT : Action.EDIT;
            case DELETE -> Action.DELETE;
            case GRID -> sneak ? Action.SETTINGS : Action.SNAP;
            default -> Action.NONE;
        };
    }
}
