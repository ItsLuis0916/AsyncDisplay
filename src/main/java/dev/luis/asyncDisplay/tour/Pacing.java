package dev.luis.asyncDisplay.tour;

public final class Pacing {

    private Pacing() {
    }

    public static int walkMillis(double distance, double speed, int minimum) {
        if (speed <= 0.0D || !Double.isFinite(distance)) return minimum;
        return Math.max(minimum, (int) Math.round(Math.max(0.0D, distance) / speed * 1000.0D));
    }

    public static int bubbleWidth(int length, double charWidth, int minimum, int maximum) {
        int wanted = (int) Math.ceil(Math.max(0, length) * charWidth * 0.56D) + 8;
        return Math.max(minimum, Math.min(Math.max(minimum, maximum), wanted));
    }

    public static String wrap(String raw, int px) {
        StringBuilder out = new StringBuilder(raw.length());
        int used = 0;
        int from = 0;
        boolean start = true;
        for (int i = 0; i <= raw.length(); i++) {
            char at = i < raw.length() ? raw.charAt(i) : ' ';
            if (at != ' ' && at != '\n') continue;
            String word = raw.substring(from, i);
            int width = width(Narrator.plain(word));
            if (!start && used + advance(' ') + width > px) {
                out.append('\n');
                used = 0;
            } else if (!start) {
                out.append(' ');
                used += advance(' ');
            }
            out.append(word);
            used += width;
            start = false;
            if (at == '\n' && i < raw.length()) {
                out.append('\n');
                used = 0;
                start = true;
            }
            from = i + 1;
        }
        return out.toString();
    }

    public static int lines(String text) {
        int lines = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }

    static int width(String plain) {
        int width = 0;
        for (int i = 0; i < plain.length(); i++) width += advance(plain.charAt(i));
        return width;
    }

    static int advance(char at) {
        return switch (at) {
            case 'i', '!', '.', ',', ':', ';', '\'', '|' -> 2;
            case 'l', '`' -> 3;
            case 'I', 't', ' ', '"', '*', '(', ')', '[', ']', '{', '}' -> 4;
            case 'f', 'k', '<', '>' -> 5;
            default -> 6;
        };
    }

    public static double[][] route(double x, double y, double z, Station station) {
        java.util.List<double[]> points = new java.util.ArrayList<>();
        points.add(new double[]{x, y, z});
        for (Station.Spot via : station.via()) points.add(new double[]{via.x(), via.y(), via.z()});
        if (station.npc() != null) points.add(new double[]{station.npc().x(), station.npc().y(), station.npc().z()});
        return points.toArray(new double[0][]);
    }

    public static double length(double[][] route) {
        double total = 0.0D;
        for (int i = 0; i + 1 < route.length; i++) total += distance(route[i], route[i + 1]);
        return total;
    }

    public static double[] along(double[][] route, double total, double fraction) {
        if (route == null || route.length == 0) return new double[]{0.0D, 0.0D, 0.0D};
        double wanted = Math.max(0.0D, Math.min(1.0D, fraction)) * total;
        for (int i = 0; i + 1 < route.length; i++) {
            double leg = distance(route[i], route[i + 1]);
            if (wanted <= leg || i + 2 == route.length) {
                double t = leg <= 0.0D ? 1.0D : Math.min(1.0D, wanted / leg);
                return new double[]{route[i][0] + (route[i + 1][0] - route[i][0]) * t,
                        route[i][1] + (route[i + 1][1] - route[i][1]) * t,
                        route[i][2] + (route[i + 1][2] - route[i][2]) * t};
            }
            wanted -= leg;
        }
        return route[route.length - 1].clone();
    }

    private static double distance(double[] a, double[] b) {
        double dx = a[0] - b[0];
        double dy = a[1] - b[1];
        double dz = a[2] - b[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
