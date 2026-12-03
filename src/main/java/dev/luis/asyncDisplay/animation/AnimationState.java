package dev.luis.asyncDisplay.animation;

import org.bukkit.Color;
import org.joml.Vector3f;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class AnimationState {

    public enum Phase {
        HOLDING,
        EXITING,
        ENTERING
    }

    private final AnimationSettings settings;

    private int frameIndex;
    private int nextFrameIndex;
    private Phase phase = Phase.HOLDING;
    private long phaseStart;
    private int phaseSerial;
    private long lastAppliedHash = Long.MIN_VALUE;

    private Vector3f baseTranslation = new Vector3f();
    private Vector3f baseScale = new Vector3f(1.0F, 1.0F, 1.0F);
    private Color baseBackground;
    private boolean baseCaptured;
    private float baseYaw;

    public AnimationState(AnimationSettings settings, long now) {
        this.settings = settings;
        this.phaseStart = now;
        this.nextFrameIndex = pickNext(0);
    }

    public AnimationSettings settings() {
        return settings;
    }

    public Phase phase() {
        return phase;
    }

    public int phaseSerial() {
        return phaseSerial;
    }

    public int frameIndex() {
        return frameIndex;
    }

    public boolean isBaseCaptured() {
        return baseCaptured;
    }

    public void captureBase(Vector3f translation, Vector3f scale, Color background, float yaw) {
        this.baseTranslation = translation == null ? new Vector3f() : new Vector3f(translation);
        this.baseScale = scale == null ? new Vector3f(1.0F, 1.0F, 1.0F) : new Vector3f(scale);
        this.baseBackground = background;
        this.baseYaw = yaw;
        this.baseCaptured = true;
    }

    public Vector3f baseTranslation() {
        return new Vector3f(baseTranslation);
    }

    public Vector3f baseScale() {
        return new Vector3f(baseScale);
    }

    public Color baseBackground() {
        return baseBackground;
    }

    public float baseYaw() {
        return baseYaw;
    }

    public Frame visibleFrame() {
        if (phase == Phase.EXITING) {
            List<Frame> frames = settings.frames();
            if (frames.isEmpty()) return null;
            return frames.get(Math.floorMod(frameIndex, frames.size()));
        }
        return currentFrame();
    }

    public Frame currentFrame() {
        List<Frame> frames = settings.frames();
        if (frames.isEmpty()) return null;
        return frames.get(Math.floorMod(frameIndex, frames.size()));
    }

    public Frame nextFrame() {
        List<Frame> frames = settings.frames();
        if (frames.isEmpty()) return null;
        return frames.get(Math.floorMod(nextFrameIndex, frames.size()));
    }

    public boolean advance(long now) {
        List<Frame> frames = settings.frames();
        if (frames.size() < 2) return false;

        long elapsed = now - phaseStart;
        long transitionMillis = settings.transition() == TransitionType.NONE ? 0L : settings.transitionMillis();

        long stagger = 0L;
        if (settings.isPerLine() && transitionMillis > 0L) {
            Frame reference = phase == Phase.EXITING ? currentFrame() : nextFrame();
            int lineCount = reference == null ? 0 : reference.lines().size();
            if (lineCount > 1) stagger = settings.rowDelayMillis() * (lineCount - 1);
        }

        switch (phase) {
            case HOLDING -> {
                Frame current = currentFrame();
                long hold = current == null ? 3000L : current.durationMillis();
                if (elapsed < hold) return false;
                if (!settings.isLoop() && nextFrameIndex <= frameIndex && !settings.isRandomOrder()) return false;
                phaseStart = now;
                phaseSerial++;
                if (transitionMillis <= 0L) {
                    frameIndex = nextFrameIndex;
                    nextFrameIndex = pickNext(frameIndex);
                    return true;
                }
                phase = Phase.EXITING;
                return false;
            }
            case EXITING -> {
                if (elapsed < transitionMillis / 2L + stagger) return false;
                phaseStart = now;
                phaseSerial++;
                phase = Phase.ENTERING;
                frameIndex = nextFrameIndex;
                nextFrameIndex = pickNext(frameIndex);
                return true;
            }
            case ENTERING -> {
                if (elapsed < transitionMillis / 2L + stagger) return false;
                phaseStart = now;
                phaseSerial++;
                phase = Phase.HOLDING;
                return false;
            }
        }
        return false;
    }

    public double phaseProgress(long now) {
        if (phase == Phase.HOLDING) return 1.0D;
        long half = Math.max(1L, settings.transitionMillis() / 2L);
        double raw = (double) (now - phaseStart) / (double) half;
        if (raw <= 0.0D) return 0.0D;
        return Math.min(1.0D, raw);
    }

    public double linePhaseProgress(long now, int lineIndex, long rowDelayMillis) {
        if (phase == Phase.HOLDING) return 1.0D;

        long half = Math.max(1L, settings.transitionMillis() / 2L);
        long delay = rowDelayMillis * lineIndex;
        double raw = (double) (now - phaseStart - delay) / (double) half;

        if (raw <= 0.0D) return 0.0D;
        return Math.min(1.0D, raw);
    }

    public double holdProgress(long now) {
        Frame frame = currentFrame();
        if (frame == null) return 0.0D;
        if (phase != Phase.HOLDING) return phase == Phase.EXITING ? 1.0D : 0.0D;

        double raw = (double) (now - phaseStart) / (double) Math.max(1L, frame.durationMillis());
        if (raw <= 0.0D) return 0.0D;
        return Math.min(1.0D, raw);
    }

    public long millisInPhase(long now) {
        return now - phaseStart;
    }

    public void skipToTransition(long now) {
        if (phase != Phase.HOLDING) return;
        Frame current = currentFrame();
        long hold = current == null ? 3000L : current.durationMillis();
        phaseStart = now - hold;
    }

    public long markApplied(long hash) {
        long previous = lastAppliedHash;
        lastAppliedHash = hash;
        return previous;
    }

    public boolean alreadyApplied(long hash) {
        return lastAppliedHash == hash;
    }

    public void resetApplied() {
        lastAppliedHash = Long.MIN_VALUE;
    }

    private int pickNext(int from) {
        List<Frame> frames = settings.frames();
        if (frames.size() < 2) return from;
        if (!settings.isRandomOrder()) {
            int next = from + 1;
            if (next >= frames.size()) return settings.isLoop() ? 0 : from;
            return next;
        }
        int candidate;
        do {
            candidate = ThreadLocalRandom.current().nextInt(frames.size());
        } while (candidate == from);
        return candidate;
    }
}
