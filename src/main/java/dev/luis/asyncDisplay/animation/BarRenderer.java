package dev.luis.asyncDisplay.animation;

public final class BarRenderer {

    private BarRenderer() {}

    public static String render(BarSettings bar, int frameIndex, int frameCount, double progress) {
        return switch (bar.mode()) {
            case NONE -> null;
            case BAR -> renderFill(bar, progress);
            case DOTS -> renderDots(bar, progress, frameCount, null);
        };
    }

    private static String renderFill(BarSettings bar, double progress) {
        String foreground = bar.foreground();
        String background = bar.background();

        int total = visibleLength(foreground);
        if (total <= 0) return background;

        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        int filled = (int) Math.round(total * clamped);

        if (filled <= 0) return background;
        if (filled >= total) return foreground;

        String reset = background.indexOf('<') >= 0 ? "<reset>" : "&r";
        return takeVisible(foreground, filled) + reset + dropVisible(background, filled);
    }

    static String renderDots(BarSettings bar, double progress, int dotCount, String shownOverride) {
        if (dotCount <= 0) return "";

        String shown = shownOverride != null ? "<" + shownOverride + ">" : bar.dotShownColor();
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        int filled = (int) Math.round(dotCount * clamped);

        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < dotCount; i++) {
            if (i > 0) builder.append(bar.dotSeparator());
            builder.append(i < filled ? shown : bar.dotPendingColor());
            builder.append(bar.dotSymbol());
        }
        return builder.toString();
    }

    static int legacyCodeLength(String template, int i) {
        char c = template.charAt(i);
        if (c != '&' && c != '§') return 0;
        if (i + 1 >= template.length()) return 0;

        if (template.charAt(i + 1) == '#' && i + 7 < template.length()) {
            for (int k = i + 2; k <= i + 7; k++) {
                if (Character.digit(template.charAt(k), 16) < 0) return 0;
            }
            return 8;
        }

        char code = Character.toLowerCase(template.charAt(i + 1));
        boolean valid = (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')
                || "klmnorx".indexOf(code) >= 0;
        return valid ? 2 : 0;
    }

    static int visibleLength(String template) {
        int count = 0;
        boolean inTag = false;
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '<') {
                inTag = true;
            } else if (c == '>') {
                inTag = false;
            } else if (!inTag) {
                int skip = legacyCodeLength(template, i);
                if (skip > 0) {
                    i += skip - 1;
                    continue;
                }
                count++;
            }
        }
        return count;
    }

    static String takeVisible(String template, int amount) {
        StringBuilder builder = new StringBuilder(template.length());
        int shown = 0;
        boolean inTag = false;

        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '<') inTag = true;

            if (inTag) {
                builder.append(c);
                if (c == '>') inTag = false;
                continue;
            }

            int skip = legacyCodeLength(template, i);
            if (skip > 0) {
                builder.append(template, i, i + skip);
                i += skip - 1;
                continue;
            }

            if (shown >= amount) break;
            builder.append(c);
            shown++;
        }
        return builder.toString();
    }

    static String dropVisible(String template, int amount) {
        StringBuilder builder = new StringBuilder(template.length());
        int skipped = 0;
        boolean inTag = false;

        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '<') inTag = true;

            if (inTag) {
                builder.append(c);
                if (c == '>') inTag = false;
                continue;
            }

            int skip = legacyCodeLength(template, i);
            if (skip > 0) {
                builder.append(template, i, i + skip);
                i += skip - 1;
                continue;
            }

            if (skipped < amount) {
                skipped++;
                continue;
            }
            builder.append(c);
        }
        return builder.toString();
    }
}
