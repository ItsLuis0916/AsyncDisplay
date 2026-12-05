package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.animation.TransitionType;

import java.util.function.ToIntFunction;

public final class LineMerge {

    private static final int LOOK_FLAGS = PacketDisplay.FLAG_ALIGN_LEFT | PacketDisplay.FLAG_ALIGN_RIGHT
            | PacketDisplay.FLAG_DEFAULT_BACKGROUND;
    private static final double EPSILON = 1.0E-9D;

    private LineMerge() {
    }

    public static boolean mergeable(AnimationSettings settings, DisplayStyle style, double lineHeight,
                                    double tolerance, ToIntFunction<String> rows) {
        if (!settings.isPerLine() || settings.interactive().isEnabled() || settings.frames().isEmpty()) return false;
        if (settings.keepUnchanged()) return false;
        TransitionType type = settings.transition();
        if (type == TransitionType.BLINDS) return false;
        boolean staggered = type != TransitionType.NONE && (!type.folds() || type.staggers());
        if (staggered && settings.rowDelayMillis() > 0L) return false;
        if (!type.folds() && settings.sound().isEnabled()) return false;
        if (settings.bar().mode() != BarMode.NONE && settings.bar().row() > 0) return false;
        if ((style.textFlags() & LOOK_FLAGS) != 0 || style.backgroundArgb() >>> 24 != 0) return false;
        if ((style.textOpacity() & 0xFF) != 0xFF) return false;
        if (Math.abs(settings.rowSpacing() - lineHeight) > tolerance + EPSILON) return false;
        for (Frame frame : settings.frames()) {
            for (String line : frame.lines()) {
                if (line == null) return false;
                if (rows.applyAsInt(TextEffect.split(line, null).body()) > 1) return false;
            }
        }
        return true;
    }
}
