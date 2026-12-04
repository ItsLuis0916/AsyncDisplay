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
    private int previousFrameIndex = -1;
    private int nextFrameIndex;
    private Phase phase = Phase.HOLDING;
    private long phaseStart;
    private long holdMillis = -1L;
    private boolean early;
    private boolean joined;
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

    public Frame previousFrame() {
        List<Frame> frames = settings.frames();
        if (frames.isEmpty() || previousFrameIndex < 0) return null;
        return frames.get(Math.floorMod(previousFrameIndex, frames.size()));
    }

    public Frame otherFrame() {
        return switch (phase) {
            case EXITING -> nextFrame();
            case ENTERING -> previousFrame();
            case HOLDING -> null;
        };
    }

    public Frame nextFrame() {
        List<Frame> frames = settings.frames();
        if (frames.isEmpty()) return null;
        return frames.get(Math.floorMod(nextFrameIndex, frames.size()));
    }

    public boolean advance(long now) {
        List<Frame> frames = settings.frames();
        if (frames.size() < 2) return false;

        boolean synced = settings.isLoop() && !settings.isRandomOrder();
        if (synced && !early) {
            Slot slot = clock(now);
            joined |= slot.phase() != Phase.ENTERING;
            return follow(joined ? slot : new Slot(Phase.HOLDING, slot.frame(), now, slot.hold()));
        }

        long elapsed = now - phaseStart;
        long transitionMillis = transitionLength();
        long stagger = stagger(currentFrame());

        switch (phase) {
            case HOLDING -> {
                if (synced && holdMillis < 0L) {
                    Slot slot = clock(now);
                    if (slot.frame() == frameIndex && slot.phase() != Phase.ENTERING) {
                        early = false;
                        phaseSerial++;
                        follow(slot);
                    }
                    return false;
                }
                Frame current = currentFrame();
                long hold = current == null ? 3000L : current.durationMillis();
                if (elapsed < hold) return false;
                if (!settings.isLoop() && nextFrameIndex <= frameIndex && !settings.isRandomOrder()) return false;
                phaseStart = now;
                holdMillis = -1L;
                phaseSerial++;
                if (transitionMillis <= 0L) {
                    previousFrameIndex = frameIndex;
                    frameIndex = nextFrameIndex;
                    nextFrameIndex = pickNext(frameIndex);
                    return true;
                }
                phase = Phase.EXITING;
                return false;
            }
            case EXITING -> {
                if (elapsed < transitionMillis / 2L + stagger + settings.exitTailMillis()) return false;
                phaseStart = now;
                phaseSerial++;
                phase = Phase.ENTERING;
                previousFrameIndex = frameIndex;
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

    private record Slot(Phase phase, int frame, long start, long hold) {
    }

    private Slot clock(long now) {
        List<Frame> frames = settings.frames();
        long half = transitionLength() / 2L;
        long tail = transitionLength() > 0L ? settings.exitTailMillis() : 0L;
        long cycle = 0L;
        for (Frame frame : frames) cycle += duration(frame) + half * 2L + tail;
        long offset = Math.floorMod(now, cycle);
        int index = 0;
        while (offset >= duration(frames.get(index)) + half * 2L + tail) {
            offset -= duration(frames.get(index)) + half * 2L + tail;
            index++;
        }
        long start = now - offset;
        long duration = duration(frames.get(index));
        long stagger = Math.min(stagger(frames.get(index)), duration / 2L);
        long hold = duration - stagger * 2L;
        if (offset < stagger) return new Slot(Phase.ENTERING, index, start - half, hold);
        if (offset < duration - stagger) return new Slot(Phase.HOLDING, index, start + stagger, hold);
        if (offset < duration + half + tail) return new Slot(Phase.EXITING, index, start + duration - stagger, hold);
        return new Slot(Phase.ENTERING, (index + 1) % frames.size(), start + duration + half + tail, hold);
    }

    private boolean follow(Slot slot) {
        boolean changed = slot.frame() != frameIndex;
        if (changed || slot.phase() != phase) phaseSerial++;
        if (changed) previousFrameIndex = Math.floorMod(slot.frame() - 1, Math.max(1, settings.frames().size()));

        phase = slot.phase();
        frameIndex = slot.frame();
        nextFrameIndex = pickNext(frameIndex);
        phaseStart = slot.start();
        holdMillis = slot.hold();
        return changed;
    }

    private static long duration(Frame frame) {
        return Math.max(1L, frame.durationMillis());
    }

    private long transitionLength() {
        return settings.transition() == TransitionType.NONE ? 0L : settings.transitionMillis();
    }

    private long stagger(Frame frame) {
        if (!settings.isPerLine() || !settings.transition().staggers() || transitionLength() <= 0L
                || frame == null) return 0L;
        return settings.rowDelayMillis() * Math.max(0, Stagger.moving(settings, frame) - 1);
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

        long length = holdMillis < 0L ? frame.durationMillis() : holdMillis;
        double raw = (double) (now - phaseStart) / (double) Math.max(1L, length);
        if (raw <= 0.0D) return 0.0D;
        return Math.min(1.0D, raw);
    }

    public long holdLeft(long now) {
        Frame frame = currentFrame();
        if (frame == null || phase == Phase.EXITING) return 0L;
        long length = holdMillis < 0L ? frame.durationMillis() : holdMillis;
        long elapsed = now - phaseStart;
        if (phase == Phase.ENTERING) elapsed -= transitionLength() / 2L + stagger(frame);
        return Math.max(0L, length - elapsed);
    }

    public long millisInPhase(long now) {
        return now - phaseStart;
    }

    public void skipToTransition(long now) {
        if (phase != Phase.HOLDING) return;
        Frame current = currentFrame();
        long hold = current == null ? 3000L : current.durationMillis();
        phaseStart = now - hold;
        holdMillis = hold;
        early = true;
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
