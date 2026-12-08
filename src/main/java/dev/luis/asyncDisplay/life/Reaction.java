package dev.luis.asyncDisplay.life;

import dev.luis.asyncDisplay.util.Conditions;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record Reaction(Trigger trigger,
                       Effect effect,
                       long delayMillis,
                       long durationMillis,
                       long cooldownMillis,
                       double range,
                       long everyMillis,
                       boolean alone,
                       String value,
                       List<String> text,
                       String color,
                       double scale,
                       double height,
                       int count,
                       long periodMillis,
                       boolean cancelOnEnd,
                       double angle,
                       String condition,
                       String subtitle) {

    public static final String KEY = "reactions";
    public static final String CONDITION = "if";
    public static final String NEWLINE = "<newline>";
    public static final String BLANK = " ";
    public static final String SUBTITLE = "subtitle";

    public static List<Reaction> readAll(ConfigurationSection root, LifeSettings settings) {
        List<Reaction> result = new ArrayList<>();
        for (Map<?, ?> raw : root.getMapList(KEY)) {
            if (result.size() >= settings.maxReactions()) break;
            Reaction reaction = read(raw, settings);
            if (reaction != null) result.add(reaction);
        }
        return List.copyOf(result);
    }

    public static boolean clicks(ConfigurationSection root) {
        for (Map<?, ?> raw : root.getMapList(KEY)) {
            Trigger trigger = Trigger.parse(raw.get("trigger"));
            if (trigger != null && trigger.click()) return true;
        }
        return false;
    }

    public static Reaction read(Map<?, ?> raw, LifeSettings settings) {
        Trigger trigger = Trigger.parse(raw.get("trigger"));
        Effect effect = parse(Effect.class, raw.get("effect"));
        if (trigger == null || effect == null) return null;
        double fallbackRange = switch (trigger) {
            case LOOK, LOOK_AWAY -> settings.lookRange();
            case NEAR, LEAVE -> settings.nearRadius();
            case IDLE -> settings.idleRadius();
            case LEFT_CLICK, RIGHT_CLICK, CLICK -> settings.clickRange();
        };
        double range = number(raw, "range", 0.0D);
        long every = (long) Math.max(0.0D, number(raw, "every-millis", 0.0D));
        if (trigger == Trigger.IDLE && every == 0L && effect.channel() == Effect.Channel.ONCE) {
            every = settings.idleEveryMillis();
        }
        long cooldown = (long) Math.max(0.0D, number(raw, "cooldown-millis", 0.0D));
        if (effect == Effect.COMMAND || effect == Effect.CONSOLE || effect == Effect.SERVER
                || effect == Effect.TELEPORT || effect == Effect.GIVE) {
            cooldown = Math.max(cooldown, settings.commandCooldownMillis());
        }
        LifeSettings.Motion motion = settings.motion();
        long period = switch (effect) {
            case SPIN -> settings.spinPeriodMillis();
            case PULSE -> motion.pulsePeriodMillis();
            case SWAY -> motion.swayPeriodMillis();
            case FLOAT -> motion.floatPeriodMillis();
            case SHAKE -> motion.shakePeriodMillis();
            case BOUNCE -> motion.bouncePeriodMillis();
            default -> settings.bobPeriodMillis();
        };
        long length = switch (effect) {
            case SHAKE -> motion.shakeDurationMillis();
            case BOUNCE -> motion.bounceDurationMillis();
            default -> 0L;
        };
        double size = effect == Effect.PULSE ? motion.pulseScale() : settings.popScale();
        double rise = switch (effect) {
            case FLOAT -> motion.floatHeight();
            case BOUNCE -> motion.bounceHeight();
            default -> settings.bobHeight();
        };
        double turn = switch (effect) {
            case FLOAT -> motion.floatAngle();
            case SHAKE -> motion.shakeAngle();
            default -> motion.swayAngle();
        };
        Object when = raw.get("when");
        return new Reaction(trigger, effect,
                (long) Math.max(0.0D, number(raw, "delay-millis", 0.0D)),
                (long) Math.max(0.0D, number(raw, "duration-millis", length)),
                cooldown,
                range > 0.0D ? range : fallbackRange,
                every,
                when != null && when.toString().equalsIgnoreCase("ALONE"),
                value(raw.get("value")),
                lines(raw.get("text")),
                string(raw, "color", settings.glowColor()).toLowerCase(Locale.ROOT),
                Math.max(0.01D, number(raw, "scale", size)),
                number(raw, "height", rise),
                (int) Math.max(1.0D, number(raw, "count", settings.particleCount())),
                (long) Math.max(effect == Effect.SHAKE || effect == Effect.BOUNCE ? 100.0D : 200.0D,
                        number(raw, "period-millis", period)),
                !String.valueOf(raw.get("cancel-on-end")).equalsIgnoreCase("false"),
                number(raw, "angle", turn),
                condition(raw.get(CONDITION)),
                value(raw.get(SUBTITLE)));
    }

    private static double number(Map<?, ?> raw, String key, double fallback) {
        return raw.get(key) instanceof Number number ? number.doubleValue() : fallback;
    }

    private static String string(Map<?, ?> raw, String key, String fallback) {
        Object value = raw.get(key);
        return value == null || value.toString().isEmpty() ? fallback : value.toString();
    }

    private static String condition(Object raw) {
        String condition = raw == null ? "" : raw.toString().trim();
        Conditions.register(condition);
        return condition;
    }

    public static String value(Object value) {
        if (value instanceof List<?> list) {
            List<String> rows = new ArrayList<>(list.size());
            for (Object row : list) {
                String text = row == null ? "" : String.valueOf(row);
                rows.add(text.isEmpty() ? BLANK : text);
            }
            return String.join(NEWLINE, rows);
        }
        return value == null ? "" : value.toString();
    }

    private static List<String> lines(Object value) {
        if (value instanceof List<?> list) return list.stream().map(String::valueOf).toList();
        return value == null ? List.of() : List.of(value.toString());
    }

    private static <E extends Enum<E>> E parse(Class<E> type, Object raw) {
        if (raw == null) return null;
        try {
            return Enum.valueOf(type, raw.toString().trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
