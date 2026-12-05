package dev.luis.asyncDisplay.animation;

import dev.luis.asyncDisplay.interact.InteractSettings;

import java.util.ArrayList;
import java.util.List;

public final class AnimationSettings {

    private final String hologramName;
    private final List<Frame> frames = new ArrayList<>();
    private final InteractSettings interactive = new InteractSettings();

    private boolean enabled = true;
    private boolean loop = true;
    private boolean randomOrder = false;

    private TransitionType transition = TransitionType.NONE;
    private Direction transitionDirection = Direction.UP;
    private long transitionMillis = 400L;
    private double transitionDistance = 0.6D;
    private Easing transitionEasing = Easing.EASE_IN_OUT;

    private Direction enterDirection = null;

    private double enterDistance = -1.0D;

    private boolean fade = true;

    private boolean fadeFull = true;

    private double fadePortion = 1.0D;

    private long fadeMillis = 0L;

    private Easing fadeEasing = Easing.LINEAR;

    private double scale = 1.0D;

    private boolean perLine = true;
    private boolean merged;
    private boolean keepUnchanged = false;

    private double rowSpacing = 0.28D;
    private double rowStartOffset = 0.0D;
    private long rowDelayMillis = 60L;

    private TextEffect textEffect;
    private String transitionSound;
    private String textEffectSound;

    private final BarSettings bar = new BarSettings();
    private final SoundSettings sound = new SoundSettings();

    public AnimationSettings(String hologramName) {
        this.hologramName = hologramName;
    }

    public double scale() {
        return scale;
    }

    public void setScale(double scale) {
        this.scale = Math.max(0.01D, scale);
    }

    public boolean block(boolean flat) {
        return !perLine && !flat;
    }

    public double blockOffset(int rows, double lineHeight) {
        return rowStartOffset - (rows - 1) * lineHeight;
    }

    public boolean isPerLine() {
        return perLine;
    }

    public void setPerLine(boolean perLine) {
        this.perLine = perLine;
    }

    public boolean merged() {
        return merged;
    }

    public void setMerged(boolean merged) {
        this.merged = merged;
    }

    public double rowSpacing() {
        return rowSpacing;
    }

    public void setRowSpacing(double rowSpacing) {
        this.rowSpacing = rowSpacing;
    }

    public double rowStartOffset() {
        return rowStartOffset;
    }

    public void setRowStartOffset(double rowStartOffset) {
        this.rowStartOffset = rowStartOffset;
    }

    public long rowDelayMillis() {
        return rowDelayMillis;
    }

    public void setRowDelayMillis(long rowDelayMillis) {
        this.rowDelayMillis = Math.max(0L, rowDelayMillis);
    }

    public TextEffect textEffect() {
        return textEffect;
    }

    public void setTextEffect(TextEffect textEffect) {
        this.textEffect = textEffect;
    }

    public String transitionSound() {
        return transitionSound;
    }

    public void setTransitionSound(String transitionSound) {
        this.transitionSound = transitionSound;
    }

    public String textEffectSound() {
        return textEffectSound;
    }

    public void setTextEffectSound(String textEffectSound) {
        this.textEffectSound = textEffectSound;
    }

    public BarSettings bar() {
        return bar;
    }

    public SoundSettings sound() {
        return sound;
    }

    public InteractSettings interactive() {
        return interactive;
    }

    public String hologramName() {
        return hologramName;
    }

    public List<Frame> frames() {
        return frames;
    }

    public boolean hasFrames() {
        return !frames.isEmpty();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLoop() {
        return loop;
    }

    public void setLoop(boolean loop) {
        this.loop = loop;
    }

    public boolean isRandomOrder() {
        return randomOrder;
    }

    public void setRandomOrder(boolean randomOrder) {
        this.randomOrder = randomOrder;
    }

    public TransitionType transition() {
        return transition;
    }

    public void setTransition(TransitionType transition) {
        this.transition = transition == null ? TransitionType.NONE : transition;
    }

    public Direction transitionDirection() {
        return transitionDirection;
    }

    public void setTransitionDirection(Direction transitionDirection) {
        this.transitionDirection = transitionDirection == null ? Direction.UP : transitionDirection;
    }

    public long transitionMillis() {
        return transitionMillis;
    }

    public void setTransitionMillis(long transitionMillis) {
        this.transitionMillis = Math.max(0L, transitionMillis);
    }

    public double transitionDistance() {
        return transitionDistance;
    }

    public void setTransitionDistance(double transitionDistance) {
        this.transitionDistance = Math.max(0.0D, transitionDistance);
    }

    public Direction enterDirection() {
        return enterDirection != null ? enterDirection : transitionDirection.opposite();
    }

    public void setEnterDirection(Direction enterDirection) {
        this.enterDirection = enterDirection;
    }

    public double enterDistance() {
        return enterDistance >= 0.0D ? enterDistance : transitionDistance;
    }

    public void setEnterDistance(double enterDistance) {
        this.enterDistance = enterDistance;
    }

    public boolean keepUnchanged() {
        return keepUnchanged;
    }

    public void setKeepUnchanged(boolean keepUnchanged) {
        this.keepUnchanged = keepUnchanged;
    }

    public boolean isFadeFull() {
        return fadeFull;
    }

    public void setFadeFull(boolean fadeFull) {
        this.fadeFull = fadeFull;
    }

    public long exitTailMillis() {
        if (transition.folds()) return Fold.GAP_MILLIS;
        return transition != TransitionType.NONE && fade && fadeFull ? Tweens.TAIL_MILLIS : 0L;
    }


    public long fadeMillis() {

        return fadeMillis > 0L ? fadeMillis : Math.max(1L, transitionMillis / 2L);
    }

    public void setFadeMillis(long fadeMillis) {
        this.fadeMillis = Math.max(0L, fadeMillis);
    }

    public double fadePortion() {
        return fadePortion;
    }

    public void setFadePortion(double fadePortion) {
        this.fadePortion = Math.max(0.05D, Math.min(1.0D, fadePortion));
    }

    public Easing fadeEasing() {
        return fadeEasing;
    }

    public void setFadeEasing(Easing fadeEasing) {
        this.fadeEasing = fadeEasing == null ? Easing.LINEAR : fadeEasing;
    }

    public boolean isFade() {
        return fade;
    }

    public void setFade(boolean fade) {
        this.fade = fade;
    }

    public Easing transitionEasing() {
        return transitionEasing;
    }

    public void setTransitionEasing(Easing transitionEasing) {
        this.transitionEasing = transitionEasing == null ? Easing.LINEAR : transitionEasing;
    }

    public boolean needsTicking() {
        if (!enabled) return false;
        if (interactive.isEnabled() && interactive.hasPages()) return true;
        if (bar.mode() != BarMode.NONE && !frames.isEmpty()) return true;
        return frames.size() > 1;
    }
}
