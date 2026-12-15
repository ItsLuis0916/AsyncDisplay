package dev.luis.asyncDisplay.dialog;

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
        return apply(base, name, text, sounds, null, null, null, null, fly, hold);
    }

    public static Station apply(Station base, String name, String text, String sounds, String title, String subtitle,
                                String chat, String voice, String fly, String hold) {
        Station next = base;
        String label = name == null ? "" : name.replace("\n", " ").strip();
        if (!label.isEmpty()) next = next.named(label);
        next = next.withText(split(text)).withSounds(split(sounds));
        if (title != null || subtitle != null || chat != null || voice != null) {
            next = next.withChannels(line(title, base.title()), line(subtitle, base.subtitle()),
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
                base.stations());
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
        return new Station(name, camera, npc, List.of(), List.of(), List.of(), List.of(), "", "", List.of(),
                null, TourConfig.DEFAULT_FLY,
                TourConfig.DEFAULT_HOLD);
    }
}
