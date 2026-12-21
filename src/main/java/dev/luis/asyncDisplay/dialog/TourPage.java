package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.tour.Bubble;
import dev.luis.asyncDisplay.tour.Station;
import dev.luis.asyncDisplay.tour.TourConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TourPage {

    private TourPage() {
    }

    public static String lines(List<String> values) {
        return String.join("\n", values);
    }

    public static final String BREAK = "---";

    public static String pages(List<String> values) {
        return String.join("\n" + BREAK + "\n", values);
    }

    public static boolean same(TourConfig config, int index, Station shown) {
        return index >= 0 && index < config.stations().size() && config.stations().get(index).equals(shown);
    }

    public static Page overview(Page page) {
        for (Page at = page; at != null; at = at.parent()) {
            if (at.form().equals(Page.TOUR)) return at;
        }
        return Page.of(Page.TOUR_OBJECT, Page.TOUR);
    }

    public static List<String> unpages(String raw) {
        List<String> pages = new ArrayList<>();
        if (raw == null) return pages;
        StringBuilder page = new StringBuilder();
        for (String line : raw.replace("\r", "").split("\n", -1)) {
            if (line.strip().equals(BREAK)) {
                flush(pages, page);
            } else {
                if (page.length() > 0) page.append('\n');
                page.append(line);
            }
        }
        flush(pages, page);
        return pages;
    }

    private static void flush(List<String> pages, StringBuilder page) {
        String text = page.toString().strip();
        if (!text.isEmpty()) pages.add(text);
        page.setLength(0);
    }

    public static List<String> split(String raw) {
        List<String> parts = new ArrayList<>();
        if (raw == null) return parts;
        for (String line : raw.replace("\r", "").split("\n")) {
            if (!line.isBlank()) parts.add(line.strip());
        }
        return parts;
    }

    public static String seconds(long millis) {
        double value = millis / 1000.0D;
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }

    public static Integer millis(String raw) {
        Double value = Dialogs.number(raw == null ? "" : raw);
        if (value == null || value < 0.0D) return null;
        return (int) Math.min(Station.MAX_MILLIS, Math.round(value * 1000.0D));
    }

    public static Station apply(Station base, String name, String text, String sounds, String fly, String hold) {
        return apply(base, name, text, sounds, null, null, fly, hold);
    }

    public static Station apply(Station base, String name, String text, String sounds,
                                String chat, String voice, String fly, String hold) {
        Station next = base;
        String label = name == null ? "" : name.replace("\n", " ").strip();
        if (!label.isEmpty()) next = next.named(label);
        if (text != null) next = next.withText(unpages(text));
        if (sounds != null) next = next.withSounds(split(sounds));
        if (chat != null || voice != null) {
            next = next.withChannels(
                    chat == null ? base.chat() : split(chat), voice == null ? base.voice() : voice(voice));
        }
        Integer flyMillis = millis(fly);
        Integer holdMillis = millis(hold);
        return next.withTimes(flyMillis == null ? base.flyMillis() : flyMillis,
                holdMillis == null ? base.holdMillis() : holdMillis);
    }

    private static String line(String raw, String fallback) {
        return raw == null ? fallback : raw.replace("\n", " ").strip();
    }

    private static String voice(String raw) {
        String value = raw.replace("\n", " ").strip();
        if (value.equalsIgnoreCase("default")) return null;
        return value.equalsIgnoreCase("off") ? "" : value;
    }

    public static TourConfig settings(TourConfig base, Boolean enabled, Boolean first, String delay, String world) {
        Integer millis = millis(delay);
        return base.with(enabled == null ? base.enabled() : enabled, first == null ? base.onFirstJoin() : first,
                millis == null ? base.joinDelayTicks() : millis / 50,
                world == null ? base.world() : world.strip());
    }

    public static TourConfig walk(TourConfig base, String speed) {
        Double value = Dialogs.number(speed == null ? "" : speed);
        if (value == null || value < 0.5D || value > 20.0D) return base;
        return new TourConfig(base.enabled(), base.onFirstJoin(), base.joinDelayTicks(), base.world(), value,
                base.stations(), base.bubble());
    }

    public static TourConfig bubble(TourConfig base, String height, String scale, String perBlock, String background) {
        Bubble now = base.bubble();
        return base.withBubble(new Bubble(ranged(height, 0.0D, 10.0D, now.height()),
                ranged(scale, 0.5D, 10.0D, now.scale()), ranged(perBlock, 0.0D, 2.0D, now.perBlock()),
                argb(background, now.background())));
    }

    private static Double ranged(String raw, double min, double max, Double fallback) {
        Double value = Dialogs.number(raw == null ? "" : raw);
        return value == null || value < min || value > max ? fallback : value;
    }

    private static String argb(String raw, String fallback) {
        String value = raw == null ? "" : raw.replace("#", "").strip();
        return value.matches("[0-9a-fA-F]{8}") ? value.toUpperCase(Locale.ROOT) : fallback;
    }

    public static Station addPoint(Station base, Station.Spot spot, boolean camera) {
        List<Station.Spot> next = new ArrayList<>(camera ? base.flyVia() : base.via());
        next.add(spot);
        return camera ? base.withFlyVia(next) : base.withVia(next);
    }

    public static Station clearPoints(Station base, boolean camera) {
        return camera ? base.withFlyVia(List.of()) : base.withVia(List.of());
    }

    public static String withFirst(List<String> cues, String picked) {
        if (picked == null || picked.isBlank()) return lines(cues);
        List<String> next = new ArrayList<>(cues);
        if (next.isEmpty()) next.add(picked);
        else next.set(0, picked);
        return lines(next);
    }

    public static String voiceText(String voice) {
        return voice == null ? "default" : voice.isEmpty() ? "off" : voice;
    }

    public static String firstCue(String sounds) {
        List<String> cues = split(sounds);
        return cues.isEmpty() ? "" : cues.getFirst();
    }

    public static Station fresh(String name, double x, double y, double z, float yaw, float pitch, double feetY) {
        Station.Spot camera = new Station.Spot(x, y, z, yaw, pitch);
        double radians = Math.toRadians(yaw);
        Station.Spot npc = new Station.Spot(x - Math.sin(radians) * 3.0D, feetY, z + Math.cos(radians) * 3.0D,
                yaw + 180.0F, 0.0F);
        return new Station(name, camera, npc, List.of(), List.of(), List.of(), List.of(), List.of(),
                null, TourConfig.DEFAULT_FLY,
                TourConfig.DEFAULT_HOLD);
    }
}
