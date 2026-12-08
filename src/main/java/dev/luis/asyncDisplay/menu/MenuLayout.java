package dev.luis.asyncDisplay.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class MenuLayout {

    public static final int TITLE = -1;

    public enum Part {
        TITLE,
        ICON,
        LABEL,
        TEXT
    }

    public record Element(int slot, Part part, double x, double y, double size, int rows) {
    }

    public record Cell(int slot, double x, double y, double halfWidth, double halfHeight) {

        boolean contains(double px, double py) {
            return Math.abs(px - x) <= halfWidth && Math.abs(py - y) <= halfHeight;
        }
    }

    public record Result(List<Element> elements, List<Cell> cells, double top, double bottom, double halfWidth) {
    }

    private static final Pattern BREAK = Pattern.compile("<newline>|<br>|\n");
    private static final double TITLE_GAP = 0.08D;
    private static final double ICON_RAISE = 0.12D;
    private static final double LABEL_DROP = 0.3D;
    private static final double BACK_ROW = 0.55D;
    private static final double CELL_FILL = 0.96D;
    private static final double LIST_ICON = 0.9D;

    private MenuLayout() {
    }

    public static Result of(MenuSpec spec, String title, List<MenuSpec.MenuButton> buttons, boolean back,
                            double textCenter) {
        boolean grid = spec.layout() == MenuSpec.Layout.GRID;
        int count = buttons.size();
        int columns = grid ? Math.max(1, Math.min(spec.columns(), Math.max(1, count))) : 1;
        int rows = count == 0 ? 0 : (count + columns - 1) / columns;
        double rowHeight = grid ? spec.cellHeight() : spec.rowHeight();
        int titleRows = title == null || title.isBlank() ? 0 : rows(title);
        double titleHeight = titleRows == 0 ? 0.0D : titleRows * 2.0D * textCenter * spec.titleSize() + TITLE_GAP;
        double backHeight = back ? (grid ? spec.cellHeight() * BACK_ROW : spec.rowHeight()) : 0.0D;
        double height = titleHeight + rows * rowHeight + backHeight;
        double top = height / 2.0D;
        double halfWidth = grid ? columns * spec.cellWidth() / 2.0D : spec.listWidth() / 2.0D;

        List<Element> elements = new ArrayList<>();
        List<Cell> cells = new ArrayList<>();
        if (titleRows > 0) {
            elements.add(text(TITLE, Part.TITLE, 0.0D, top - titleHeight / 2.0D, spec.titleSize(), titleRows,
                    textCenter));
        }
        for (int slot = 0; slot < count; slot++) {
            MenuSpec.MenuButton button = buttons.get(slot);
            int row = slot / columns;
            double y = top - titleHeight - (row + 0.5D) * rowHeight;
            if (grid) {
                int inRow = row == rows - 1 ? count - row * columns : columns;
                double x = (slot % columns - (inRow - 1) / 2.0D) * spec.cellWidth();
                cells.add(new Cell(slot, x, y, spec.cellWidth() * CELL_FILL / 2.0D, rowHeight * CELL_FILL / 2.0D));
                gridButton(spec, button, slot, x, y, textCenter, elements);
            } else {
                cells.add(new Cell(slot, 0.0D, y, halfWidth, rowHeight * CELL_FILL / 2.0D));
                listButton(spec, button, slot, y, halfWidth, textCenter, elements);
            }
        }
        if (back) {
            int slot = count;
            double y = -top + backHeight / 2.0D;
            double half = grid ? Math.max(spec.cellWidth() / 2.0D, halfWidth / 2.0D) : halfWidth;
            cells.add(new Cell(slot, 0.0D, y, half, backHeight * CELL_FILL / 2.0D));
            elements.add(text(slot, Part.TEXT, 0.0D, y, spec.labelSize(), 1, textCenter));
        }
        return new Result(elements, cells, top, -top, halfWidth);
    }

    private static void gridButton(MenuSpec spec, MenuSpec.MenuButton button, int slot, double x, double y,
                                   double textCenter, List<Element> elements) {
        if (button.kind() == MenuSpec.Kind.TEXT) {
            elements.add(text(slot, Part.TEXT, x, y, spec.textSize(), rows(button.label()), textCenter));
            return;
        }
        boolean labelled = !button.label().isBlank();
        double raise = labelled ? spec.cellHeight() * ICON_RAISE : 0.0D;
        elements.add(new Element(slot, Part.ICON, x, y + raise, spec.iconSize(), 1));
        if (labelled) {
            elements.add(text(slot, Part.LABEL, x, y - spec.cellHeight() * LABEL_DROP, spec.labelSize(),
                    rows(button.label()), textCenter));
        }
    }

    private static void listButton(MenuSpec spec, MenuSpec.MenuButton button, int slot, double y, double halfWidth,
                                   double textCenter, List<Element> elements) {
        if (button.kind() == MenuSpec.Kind.TEXT) {
            elements.add(text(slot, Part.TEXT, 0.0D, y, spec.textSize(), rows(button.label()), textCenter));
            return;
        }
        double icon = Math.min(spec.iconSize(), spec.rowHeight() * LIST_ICON);
        elements.add(new Element(slot, Part.ICON, -halfWidth + icon * 0.6D, y, icon, 1));
        if (!button.label().isBlank()) {
            elements.add(text(slot, Part.LABEL, icon * 0.6D, y, spec.labelSize(), rows(button.label()), textCenter));
        }
    }

    private static Element text(int slot, Part part, double x, double centerY, double size, int rows,
                                double textCenter) {
        return new Element(slot, part, x, centerY - rows * textCenter * size, size, rows);
    }

    public static int rows(String raw) {
        if (raw == null || raw.isEmpty()) return 1;
        return BREAK.split(raw, -1).length;
    }

    public static int hit(List<Cell> cells, double x, double y) {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (Cell cell : cells) {
            if (!cell.contains(x, y)) continue;
            double dx = x - cell.x();
            double dy = y - cell.y();
            double distance = dx * dx + dy * dy;
            if (distance >= bestDistance) continue;
            bestDistance = distance;
            best = cell.slot();
        }
        return best;
    }
}
