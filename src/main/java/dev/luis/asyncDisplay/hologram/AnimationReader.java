package dev.luis.asyncDisplay.hologram;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.BarGrow;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BarSettings;
import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.SoundSettings;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;
import org.bukkit.configuration.ConfigurationSection;


public final class AnimationReader {

    private AnimationReader() {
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

        return entry;
    }
}
