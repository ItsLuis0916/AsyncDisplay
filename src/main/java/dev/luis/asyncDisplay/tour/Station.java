package dev.luis.asyncDisplay.tour;

import java.util.List;

public record Station(String name, Spot camera, Spot npc, List<Spot> via, List<Spot> flyVia, List<String> text, List<String> sounds, String title,
                      String subtitle, List<String> chat, String voice, int flyMillis, int holdMillis) {

    public record Spot(double x, double y, double z, float yaw, float pitch) {

        public static Spot parse(Object raw) {
            if (raw == null) return null;
            String[] parts = String.valueOf(raw).trim().replace(',', '.').split("\\s+");
            if (parts.length < 3 || parts.length > 5) return null;
            try {
                double[] values = new double[5];
                for (int i = 0; i < parts.length; i++) {
                    values[i] = Double.parseDouble(parts[i]);
                    if (!Double.isFinite(values[i])) return null;
                }
                return new Spot(values[0], values[1], values[2], (float) values[3], (float) values[4]);
            } catch (NumberFormatException exception) {
                return null;
            }
        }

        public String write(boolean pitched) {
            String base = number(x) + " " + number(y) + " " + number(z) + " " + number(yaw);
            return pitched ? base + " " + number(pitch) : base;
        }

        private static String number(double value) {
            double rounded = Math.round(value * 100.0D) / 100.0D;
            return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
        }
    }

    public static final int MIN_FLY = 200;
    public static final int MAX_MILLIS = 600_000;

    public Station {
        via = List.copyOf(via);
        flyVia = List.copyOf(flyVia);
        text = List.copyOf(text);
        sounds = List.copyOf(sounds);
        chat = List.copyOf(chat);
        title = title == null ? "" : title;
        subtitle = subtitle == null ? "" : subtitle;
    }

    public Station withCamera(Spot spot) {
        return new Station(name, spot, npc, via, flyVia, text, sounds, title, subtitle, chat, voice, flyMillis, holdMillis);
    }

    public Station withNpc(Spot spot) {
        return new Station(name, camera, spot, via, flyVia, text, sounds, title, subtitle, chat, voice, flyMillis, holdMillis);
    }

    public Station withVia(List<Spot> points) {
        return new Station(name, camera, npc, points, flyVia, text, sounds, title, subtitle, chat, voice, flyMillis,
                holdMillis);
    }

    public Station withFlyVia(List<Spot> points) {
        return new Station(name, camera, npc, via, points, text, sounds, title, subtitle, chat, voice, flyMillis,
                holdMillis);
    }

    public Station withText(List<String> pages) {
        return new Station(name, camera, npc, via, flyVia, pages, sounds, title, subtitle, chat, voice, flyMillis, holdMillis);
    }

    public Station withSounds(List<String> cues) {
        return new Station(name, camera, npc, via, flyVia, text, cues, title, subtitle, chat, voice, flyMillis, holdMillis);
    }

    public Station withChannels(String nextTitle, String nextSubtitle, List<String> lines, String nextVoice) {
        return new Station(name, camera, npc, via, flyVia, text, sounds, nextTitle, nextSubtitle, lines, nextVoice, flyMillis,
                holdMillis);
    }

    public Station withTimes(int fly, int hold) {
        return new Station(name, camera, npc, via, flyVia, text, sounds, title, subtitle, chat, voice,
                Math.max(MIN_FLY, Math.min(MAX_MILLIS, fly)), Math.max(0, Math.min(MAX_MILLIS, hold)));
    }

    public Station named(String label) {
        return new Station(label, camera, npc, via, flyVia, text, sounds, title, subtitle, chat, voice, flyMillis, holdMillis);
    }
}
