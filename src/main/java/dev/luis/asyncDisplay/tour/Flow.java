package dev.luis.asyncDisplay.tour;

import java.util.function.IntUnaryOperator;

public final class Flow {

    public enum Phase {
        FLY,
        HOLD,
        DONE
    }

    public static final int FLIGHT = 1;
    public static final int HOLDING = 2;
    public static final int FINISHED = 4;
    public static final int JUMPED = 8;
    public static final int RETELL = 16;

    private final int stations;
    private final IntUnaryOperator fly;
    private final IntUnaryOperator hold;
    private final int exitMillis;
    private int target;
    private Phase phase = Phase.FLY;
    private double elapsed;
    private double duration;
    private boolean paused;
    private int events;

    public Flow(int stations, int first, IntUnaryOperator fly, IntUnaryOperator hold, int exitMillis) {
        this.stations = Math.max(0, stations);
        this.fly = fly;
        this.hold = hold;
        this.exitMillis = Math.max(0, exitMillis);
        flight(Math.max(0, Math.min(first, this.stations)), false);
    }

    public int target() {
        return target;
    }

    public Phase phase() {
        return phase;
    }

    public boolean paused() {
        return paused;
    }

    public boolean outro() {
        return target >= stations;
    }

    public double progress() {
        if (phase != Phase.FLY) return 1.0D;
        return duration <= 0.0D ? 1.0D : Math.min(1.0D, elapsed / duration);
    }

    public double progressAhead(double extraMillis) {
        if (phase != Phase.FLY) return 1.0D;
        return duration <= 0.0D ? 1.0D : Math.min(1.0D, (elapsed + Math.max(0.0D, extraMillis)) / duration);
    }

    public double held() {
        return phase == Phase.HOLD ? elapsed : 0.0D;
    }

    public int take() {
        int taken = events;
        events = 0;
        return taken;
    }

    public void next() {
        if (phase == Phase.DONE || target >= stations) return;
        flight(target + 1, false);
        events |= JUMPED;
    }

    public void previous() {
        if (phase == Phase.DONE || stations == 0) return;
        if (phase == Phase.HOLD && target == 0) {
            elapsed = 0.0D;
            events |= RETELL;
            return;
        }
        flight(Math.max(0, Math.min(target, stations - 1) - (phase == Phase.FLY && target >= stations ? 0 : 1)), false);
        events |= JUMPED;
    }

    public void exit() {
        if (phase == Phase.DONE) return;
        paused = false;
        if (target >= stations && phase == Phase.FLY) return;
        flight(stations, true);
    }

    public boolean togglePause() {
        paused = !paused;
        return paused;
    }

    public void tick(double millis, double speed, boolean canLeave) {
        if (paused || phase == Phase.DONE) return;
        elapsed += Math.max(0.0D, millis) * Math.max(0.0D, speed);
        if (phase == Phase.FLY) {
            if (elapsed < duration) return;
            if (target >= stations) {
                phase = Phase.DONE;
                events |= FINISHED;
                return;
            }
            hold(target);
            return;
        }
        if (elapsed >= duration && canLeave) flight(target + 1, false);
    }

    private void flight(int index, boolean exiting) {
        target = index;
        phase = Phase.FLY;
        elapsed = 0.0D;
        duration = exiting ? exitMillis : Math.max(0, fly.applyAsInt(index));
        events |= FLIGHT;
    }

    private void hold(int index) {
        target = index;
        phase = Phase.HOLD;
        elapsed = 0.0D;
        duration = Math.max(0, hold.applyAsInt(index));
        events |= HOLDING;
    }
}
