package dev.luis.asyncDisplay.npc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class Emote {

    private enum Kind {
        WAVE,
        SWING,
        SIT,
        LOOK_AROUND,
        NOD,
        SNEAK,
        SHAKE,
        NONE
    }

    public record Timing(int durationTicks, int intervalTicks, float angle) {
    }

    public record Frame(boolean swing, boolean sit, float yawOffset, float pitchOffset, boolean sneak, boolean done) {
    }

    private static final Frame DONE = new Frame(false, false, 0.0F, 0.0F, false, true);
    private static final String CHAIN = "[>,]";

    public static final Emote WAVE = new Emote("WAVE", Kind.WAVE);
    public static final Emote SWING = new Emote("SWING", Kind.SWING);
    public static final Emote SIT = new Emote("SIT", Kind.SIT);
    public static final Emote LOOK_AROUND = new Emote("LOOK_AROUND", Kind.LOOK_AROUND);
    public static final Emote NOD = new Emote("NOD", Kind.NOD);
    public static final Emote SNEAK = new Emote("SNEAK", Kind.SNEAK);
    public static final Emote SHAKE = new Emote("SHAKE", Kind.SHAKE);

    private static final List<Emote> BUILT_IN = List.of(WAVE, SWING, SIT, LOOK_AROUND, NOD, SNEAK, SHAKE);
    private static volatile Map<String, Emote> extra = Map.of();
    private static volatile Set<String> loops = Set.of();

    private final String name;
    private final Kind kind;

    private Emote(String name, Kind kind) {
        this.name = name;
        this.kind = kind;
    }

    public static void register(Map<String, String> fallbacks) {
        register(fallbacks, Set.of());
    }

    public static void register(Map<String, String> fallbacks, Set<String> looping) {
        loops = looping.stream().map(Emote::normalize).collect(Collectors.toUnmodifiableSet());
        Map<String, Emote> found = new LinkedHashMap<>();
        fallbacks.forEach((key, fallback) -> {
            String name = normalize(key);
            if (name.isEmpty() || builtIn(name) != null) return;
            Emote base = builtIn(normalize(fallback));
            found.put(name, new Emote(name, base == null ? Kind.NONE : base.kind));
        });
        extra = Collections.unmodifiableMap(found);
    }

    public static Emote[] values() {
        List<Emote> all = new ArrayList<>(BUILT_IN);
        all.addAll(extra.values());
        return all.toArray(new Emote[0]);
    }

    public static Emote parse(String raw) {
        if (raw == null) return null;
        String value = normalize(raw);
        Emote found = builtIn(value);
        return found != null ? found : extra.get(value);
    }

    public static List<Emote> chain(String raw) {
        if (raw == null) return List.of();
        List<Emote> result = new ArrayList<>();
        for (String part : raw.replace("[", "").replace("]", "").split(CHAIN)) {
            if (part.isBlank()) continue;
            Emote emote = parse(part);
            if (emote == null) return List.of();
            result.add(emote);
        }
        return List.copyOf(result);
    }

    private static Emote builtIn(String name) {
        for (Emote emote : BUILT_IN) {
            if (emote.name.equals(name)) return emote;
        }
        return null;
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
    }

    public String name() {
        return name;
    }

    public String key() {
        return name.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public String title() {
        String words = key().replace('-', ' ');
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    public static List<String> choices(Object fallback, List<Emote> supported) {
        boolean idle = Kind.NONE.name().equals(String.valueOf(fallback));
        List<String> choices = new ArrayList<>();
        if (idle) choices.add(Kind.NONE.name());
        for (Emote emote : supported) {
            if (idle) choices.add(emote.name());
            else if (!emote.loop()) choices.add(emote.key());
        }
        return choices;
    }

    public String baseKey() {
        return kind.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public boolean loop() {
        return loops.contains(name);
    }

    public boolean rigOnly() {
        return builtIn(name) == null;
    }

    public boolean needsArm() {
        return kind != Kind.SIT && kind != Kind.LOOK_AROUND && kind != Kind.NOD && kind != Kind.SNEAK
                && kind != Kind.SHAKE;
    }

    public Frame frame(Timing timing, long previousTick, long tick) {
        if (tick >= timing.durationTicks()) return DONE;
        long interval = Math.max(1, timing.intervalTicks());
        boolean swing = switch (kind) {
            case WAVE -> previousTick < 0L || tick / interval > previousTick / interval;
            case SWING -> previousTick < 0L;
            case SIT, LOOK_AROUND, NOD, SNEAK, SHAKE, NONE -> false;
        };
        float fade = (float) Math.sin(Math.PI * tick / timing.durationTicks());
        float offset = switch (kind) {
            case LOOK_AROUND -> (float) (Math.sin(2.0D * Math.PI * tick / timing.durationTicks()) * timing.angle());
            case SHAKE -> (float) (Math.sin(2.0D * Math.PI * tick / interval) * timing.angle()) * fade;
            default -> 0.0F;
        };
        float pitch = kind == Kind.NOD
                ? (float) ((1.0D - Math.cos(2.0D * Math.PI * tick / interval)) / 2.0D * timing.angle()) * fade
                : 0.0F;
        boolean sneak = kind == Kind.SNEAK && tick / interval % 2L == 0L;
        return new Frame(swing, kind == Kind.SIT, offset, pitch, sneak, false);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Emote emote && emote.name.equals(name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    @Override
    public String toString() {
        return name;
    }
}
