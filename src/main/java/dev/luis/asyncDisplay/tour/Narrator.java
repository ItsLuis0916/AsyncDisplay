package dev.luis.asyncDisplay.tour;

import dev.luis.asyncDisplay.animation.TextEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class Narrator {

    private static final Pattern TAGS = Pattern.compile("<[^<>]*>");

    private final List<String> pages;
    private final List<Integer> lengths = new ArrayList<>();
    private final TextEffect effect;
    private final long step;
    private int page;
    private double elapsed;
    private int spoken;
    private int words;
    private boolean finished;

    public Narrator(List<String> pages, long stepMillis) {
        this.pages = List.copyOf(pages);
        this.step = Math.max(1L, stepMillis);
        TextEffect base = TextEffect.defaults(TextEffect.Type.TYPEWRITER);
        this.effect = new TextEffect(base.type(), step, base.width(), base.first(), base.second(),
                base.durationMillis(), base.charset(), "", base.gap(), base.updateMillis(), base.colorSteps());
        for (String raw : this.pages) lengths.add(plain(raw).length());
        finished = this.pages.isEmpty();
    }

    public void tick(double millis, double speed) {
        if (finished) return;
        elapsed = Math.min(elapsed + Math.max(0.0D, millis) * Math.max(0.0D, speed), typed());
    }

    private double typed() {
        return (double) lengths.get(page) * step;
    }

    public boolean waiting() {
        return !finished && !pages.isEmpty() && elapsed >= typed();
    }

    public void click() {
        if (finished || pages.isEmpty()) return;
        if (!waiting()) {
            elapsed = typed();
            return;
        }
        if (page + 1 >= pages.size()) {
            finished = true;
            return;
        }
        page++;
        elapsed = 0.0D;
        spoken = 0;
    }

    public int shown() {
        if (pages.isEmpty()) return 0;
        return (int) Math.min(lengths.get(page), (long) (elapsed / step));
    }

    public String text() {
        return pages.isEmpty() ? "" : effect.apply(pages.get(page), (long) elapsed);
    }

    public String padded() {
        if (pages.isEmpty()) return "";
        String plain = plain(pages.get(page));
        int from = Math.min(plain.length(), shown());
        StringBuilder out = new StringBuilder(text());
        int line = 0;
        for (int i = from; i < plain.length(); i++) {
            char at = plain.charAt(i);
            if (at == '\n') {
                out.append(" ".repeat(Math.round(line / 4.0F))).append('\n');
                line = 0;
            } else {
                line += Pacing.advance(at);
            }
        }
        return out.append(" ".repeat(Math.round(line / 4.0F))).toString();
    }

    public String plainPage() {
        return pages.isEmpty() ? "" : plain(pages.get(page));
    }

    public int page() {
        return page;
    }

    public int length() {
        return pages.isEmpty() ? 0 : lengths.get(page);
    }

    public int pages() {
        return pages.size();
    }

    public boolean done() {
        return finished;
    }

    public int words() {
        if (pages.isEmpty()) return 0;
        String text = plain(pages.get(page));
        int count = 0;
        int limit = Math.min(shown(), text.length());
        for (int i = spoken; i < limit; i++) {
            char at = text.charAt(i);
            if (at == ' ' || at == '\n') count++;
        }
        if (shown() >= text.length() && spoken < text.length() && !text.isEmpty()) count++;
        spoken = Math.max(spoken, limit);
        words += count;
        return count;
    }

    public int spokenWords() {
        return words;
    }

    public static String plain(String raw) {
        return TAGS.matcher(raw).replaceAll("");
    }
}
