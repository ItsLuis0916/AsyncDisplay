package dev.luis.asyncDisplay.interact;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class ActionValues {

    public record Spot(String world, double x, double y, double z, Float yaw, Float pitch) {
    }

    public record Gift(String item, int amount, String name, List<String> lore) {
    }

    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final String LORE = "|";

    private ActionValues() {
    }

    public static Spot spot(String raw) {
        if (raw == null) return null;
        String[] parts = SPACES.split(raw.trim());
        if (parts.length != 4 && parts.length != 6) return null;
        Double x = number(parts[1]);
        Double y = number(parts[2]);
        Double z = number(parts[3]);
        if (parts[0].isEmpty() || x == null || y == null || z == null) return null;
        if (parts.length == 4) return new Spot(parts[0], x, y, z, null, null);
        Double yaw = number(parts[4]);
        Double pitch = number(parts[5]);
        if (yaw == null || pitch == null) return null;
        return new Spot(parts[0], x, y, z, yaw.floatValue(), pitch.floatValue());
    }

    public static Gift gift(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] sections = raw.split(Pattern.quote(LORE), -1);
        String[] head = SPACES.split(sections[0].trim(), 3);
        if (head[0].isEmpty()) return null;
        int amount = 1;
        int nameFrom = 1;
        if (head.length > 1) {
            Double parsed = number(head[1]);
            if (parsed != null) {
                if (parsed < 1 || parsed != Math.rint(parsed)) return null;
                amount = (int) Math.min(Integer.MAX_VALUE, parsed.longValue());
                nameFrom = 2;
            }
        }
        StringBuilder name = new StringBuilder();
        for (int i = nameFrom; i < head.length; i++) {
            if (!name.isEmpty()) name.append(' ');
            name.append(head[i]);
        }
        List<String> lore = new ArrayList<>();
        for (int i = 1; i < sections.length; i++) lore.add(sections[i].trim());
        return new Gift(head[0], amount, name.toString().trim(), lore);
    }

    private static Double number(String raw) {
        try {
            double value = Double.parseDouble(raw.replace(',', '.'));
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
