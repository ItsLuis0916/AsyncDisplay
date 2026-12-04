package dev.luis.asyncDisplay.hologram;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.BarGrow;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BarSettings;
import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.interact.ClickButton;
import dev.luis.asyncDisplay.interact.HoloPage;
import dev.luis.asyncDisplay.interact.InteractSettings;
import dev.luis.asyncDisplay.interact.PageLine;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class AnimationReader {

    private AnimationReader() {
    }

    public static String hint(ObjectType type, ConfigurationSection config) {
        Object frames = config.get("animation.frames");
        if (frames == null) return null;
        if (!(frames instanceof List<?> list)) return "hint.frames-not-list";
        if (list.isEmpty()) return null;
        if (type != ObjectType.HOLOGRAM || !config.getString("content", "TEXT").equalsIgnoreCase("TEXT")) {
            return "hint.frames-unused";
        }
        if (!config.getBoolean("animation.enabled", true)) return "hint.frames-disabled";
        ConfigurationSection pages = config.getConfigurationSection("animation.interactive.pages");
        return config.getBoolean("animation.interactive.enabled", false) && pages != null
                && !pages.getKeys(false).isEmpty() ? "hint.frames-paged" : null;
    }

    public static AnimationSettings read(String name, ConfigurationSection section) {
        AnimationSettings entry = new AnimationSettings(name);
        entry.setEnabled(section.getBoolean("enabled", true));
        entry.setLoop(section.getBoolean("loop", true));
        entry.setRandomOrder(section.getBoolean("random-order", false));

        entry.setTransition(TransitionType.parse(section.getString("transition.type"), TransitionType.NONE));
        entry.setTransitionDirection(Direction.parse(section.getString("transition.direction"), Direction.UP));
        entry.setTransitionMillis(section.getLong("transition.duration-millis", 400L));
        entry.setTransitionDistance(section.getDouble("transition.distance", 0.6D));
        entry.setTransitionEasing(Easing.parse(section.getString("transition.easing"), Easing.EASE_IN_OUT));
        entry.setEnterDirection(Direction.parse(section.getString("transition.enter-direction"), null));
        entry.setEnterDistance(section.getDouble("transition.enter-distance", -1.0D));
        entry.setFade(section.getBoolean("transition.fade", true));
        entry.setFadePortion(section.getDouble("transition.fade-portion", 1.0D));
        entry.setFadeFull(section.getBoolean("transition.fade-full", true));

        entry.setFadeMillis(section.getLong("transition.fade-millis", 0L));
        entry.setFadeEasing(Easing.parse(section.getString("transition.fade-easing"), Easing.LINEAR));

        entry.setScale(section.getDouble("scale", 1.0D));
        entry.setTextEffect(TextEffect.read(section.getConfigurationSection("text-effect")));
        entry.setTransitionSound(section.getString("transition.sound"));
        entry.setTextEffectSound(section.getString("text-effect.sound"));
        entry.setPerLine(section.getBoolean("lines.per-line", true));
        entry.setKeepUnchanged(section.getBoolean("lines.keep-unchanged", false));

        entry.setRowSpacing(section.getDouble("lines.row-spacing", 0.28D));
        entry.setRowStartOffset(section.getDouble("lines.row-start-offset", 0.0D));
        entry.setRowDelayMillis(section.getLong("lines.row-delay-millis", 60L));

        BarSettings bar = entry.bar();
        bar.setMode(BarMode.parse(section.getString("bar.mode"), BarMode.NONE));
        bar.setOffsetY(section.getDouble("bar.offset-y", -0.35D));
        bar.setHalfWidth(section.getDouble("bar.half-width", 0.5D));
        bar.setGrow(BarGrow.parse(section.getString("bar.grow"), BarGrow.BOTH));

        bar.setOffsetX(section.getDouble("bar.offset-x", 0.0D));
        bar.setThickness(section.getDouble("bar.thickness", 1.0D));
        bar.setRow(section.getInt("bar.row", -1));
        bar.setFollowFrameColor(section.getBoolean("bar.follow-frame-color", true));
        bar.setLength(section.getDouble("bar.length", 1.0D));
        bar.setTextShadow(section.getBoolean("bar.text-shadow", false));
        bar.setAnimate(section.getBoolean("bar.animate", true));
        bar.setBackground(section.getString("bar.background", bar.background()));
        bar.setForeground(section.getString("bar.foreground", bar.foreground()));
        bar.setBackdrop(section.getString("bar.backdrop", bar.backdrop()));
        bar.setDotCount(section.getInt("bar.dot-count", 10));
        bar.setDotSymbol(section.getString("bar.dot-symbol", bar.dotSymbol()));
        bar.setDotSeparator(section.getString("bar.dot-separator", bar.dotSeparator()));
        bar.setDotShownColor(section.getString("bar.dot-shown-color", bar.dotShownColor()));
        bar.setDotPendingColor(section.getString("bar.dot-pending-color", bar.dotPendingColor()));

        SoundSettings sound = entry.sound();
        sound.setEnabled(section.getBoolean("sound.enabled", false));
        sound.setKey(section.getString("sound.key", sound.key()));
        sound.setVolume((float) section.getDouble("sound.volume", 0.35D));
        sound.setPitchMin((float) section.getDouble("sound.pitch-min", 1.6D));
        sound.setPitchMax((float) section.getDouble("sound.pitch-max", 2.0D));
        sound.setRadius(section.getDouble("sound.radius", 16.0D));

        readInteractive(entry.interactive(), section);

        long defaultDuration = section.getLong("frame-duration-millis", 4000L);

        List<?> rawFrames = section.getList("frames");
        if (rawFrames != null) {
            for (Object raw : rawFrames) {
                Frame frame = readFrame(raw, defaultDuration);
                if (frame != null) entry.frames().add(frame);
            }
        }
        return entry;
    }

    private static void readInteractive(InteractSettings interactive, ConfigurationSection section) {
        interactive.setEnabled(section.getBoolean("interactive.enabled", false));

        interactive.setHoverScale(section.getDouble("interactive.hover.scale", 1.3D));
        interactive.setHoverMillis(section.getLong("interactive.hover.duration-millis", 120L));
        interactive.setHoverHalfWidth(section.getDouble("interactive.hover.half-width", 0.9D));
        interactive.setHoverHalfHeight(section.getDouble("interactive.hover.half-height", 0.5D));
        interactive.setMaxDistance(section.getDouble("interactive.hover.max-distance", 8.0D));
        interactive.setOnlyClickable(section.getBoolean("interactive.hover.only-clickable", true));
        readInteractSound(interactive.hoverSound(), section, "interactive.hover.sound", false);

        interactive.setSwitchMillis(section.getLong("interactive.switch.millis", 150L));
        interactive.setSwitchDistance(section.getDouble("interactive.switch.distance", 0.8D));
        interactive.setSwitchEasing(Easing.parse(section.getString("interactive.switch.easing"),
                Easing.EASE_IN_OUT_CUBIC));
        interactive.setSwitchRowDelayMillis(section.getLong("interactive.switch.row-delay-millis", 0L));
        interactive.setSwitchOutDirection(Direction.parse(section.getString("interactive.switch.out-direction"),
                Direction.RIGHT));
        interactive.setSwitchInDirection(Direction.parse(section.getString("interactive.switch.in-direction"),
                Direction.LEFT));
        interactive.setSwitchOutEasing(Easing.parse(section.getString("interactive.switch.out-easing"),
                Easing.parse(section.getString("interactive.switch.easing"), Easing.EASE_IN_CUBIC)));
        interactive.setSwitchInEasing(Easing.parse(section.getString("interactive.switch.in-easing"),
                Easing.parse(section.getString("interactive.switch.easing"), Easing.EASE_OUT_CUBIC)));

        interactive.setButton(ClickButton.parse(section.getString("interactive.click.button"), ClickButton.ANY));
        interactive.setClickCooldownMillis(section.getLong("interactive.click.cooldown-millis", 300L));
        interactive.setCancelClick(section.getBoolean("interactive.click.cancel-event", true));
        readInteractSound(interactive.clickSound(), section, "interactive.click.sound", true);

        interactive.pages().clear();

        ConfigurationSection pages = section.getConfigurationSection("interactive.pages");
        if (pages == null) return;

        for (String pageName : pages.getKeys(false)) {
            ConfigurationSection pageSection = pages.getConfigurationSection(pageName);
            if (pageSection == null) continue;

            List<PageLine> lines = new ArrayList<>();
            List<?> rawLines = pageSection.getList("lines");
            if (rawLines != null) {
                int cursor = 0;
                for (Object raw : rawLines) {
                    PageLine line = readPageLine(raw, cursor);
                    if (line == null) continue;
                    lines.add(line);
                    cursor = line.line() + 1;
                }
            }

            interactive.pages().add(new HoloPage(pageName, lines));
        }
    }

    private static void readInteractSound(SoundSettings sound,
                                          ConfigurationSection section,
                                          String path,
                                          boolean enabled) {

        sound.setEnabled(section.getBoolean(path + ".enabled", enabled));
        sound.setKey(section.getString(path + ".key", sound.key()));
        sound.setVolume((float) section.getDouble(path + ".volume", sound.volume()));
        sound.setPitchMin((float) section.getDouble(path + ".pitch", sound.pitchMin()));
        sound.setPitchMax(sound.pitchMin());
    }

    @SuppressWarnings("unchecked")
    private static PageLine readPageLine(Object raw, int cursor) {
        if (raw instanceof String text) {
            return new PageLine(text, null, cursor, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, null, false, null, null);
        }

        if (!(raw instanceof Map<?, ?> map)) return null;

        Map<String, Object> typed = (Map<String, Object>) map;

        Object text = typed.get("text");
        Object hoverText = typed.get("hover-text");
        Object line = typed.get("line");
        Object offsetX = typed.get("offset-x");
        Object offsetY = typed.get("offset-y");
        Object offsetZ = typed.get("offset-z");
        Object lineScale = typed.get("scale");
        Object halfWidth = typed.get("half-width");
        Object hoverScale = typed.get("hover-scale");
        Object hitOffsetY = typed.get("hit-offset-y");
        Object hitHalfHeight = typed.get("hit-half-height");
        Object hoverable = typed.get("hoverable");
        Object fixed = typed.get("static");
        Object click = typed.get("click");
        Object hoverGroup = typed.get("hover-group");

        return new PageLine(
                text == null ? "" : String.valueOf(text),
                hoverText == null ? null : String.valueOf(hoverText),
                line instanceof Number lineNumber ? lineNumber.intValue() : cursor,
                offsetX instanceof Number offsetNumber ? offsetNumber.doubleValue() : 0.0D,
                offsetY instanceof Number offsetYNumber ? offsetYNumber.doubleValue() : 0.0D,
                offsetZ instanceof Number offsetZNumber ? offsetZNumber.doubleValue() : 0.0D,
                lineScale instanceof Number lineScaleNumber ? lineScaleNumber.doubleValue() : 0.0D,
                halfWidth instanceof Number widthNumber ? widthNumber.doubleValue() : 0.0D,
                hoverScale instanceof Number scaleNumber ? scaleNumber.doubleValue() : 0.0D,
                hitOffsetY instanceof Number hitOffsetNumber ? hitOffsetNumber.doubleValue() : 0.0D,
                hitHalfHeight instanceof Number hitHeightNumber ? hitHeightNumber.doubleValue() : 0.0D,
                hoverable instanceof Boolean flag ? flag : null,
                fixed instanceof Boolean fixedFlag && fixedFlag,
                click == null ? null : String.valueOf(click),
                hoverGroup == null ? null : String.valueOf(hoverGroup));
    }

    @SuppressWarnings("unchecked")
    private static Frame readFrame(Object raw, long defaultDuration) {
        if (raw instanceof String single) {
            return new Frame(List.of(single), defaultDuration);
        }

        if (raw instanceof List<?> list) {
            List<String> lines = new ArrayList<>(list.size());
            for (Object line : list) lines.add(String.valueOf(line));
            return new Frame(lines, defaultDuration);
        }

        if (raw instanceof Map<?, ?> map) {
            Map<String, Object> typed = (Map<String, Object>) map;
            Object text = typed.get("text");
            List<String> lines = new ArrayList<>();

            if (text instanceof List<?> list) {
                for (Object line : list) lines.add(String.valueOf(line));
            } else if (text != null) {
                lines.add(String.valueOf(text));
            }

            long duration = defaultDuration;
            Object rawDuration = typed.get("duration-millis");
            if (rawDuration instanceof Number number) duration = number.longValue();

            Object rawCommand = typed.get("click-command");
            String clickCommand = rawCommand == null ? null : String.valueOf(rawCommand);

            return new Frame(lines, duration, clickCommand);
        }

        return null;
    }
}
