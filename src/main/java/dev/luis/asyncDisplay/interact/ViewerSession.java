package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.animation.Tweens;

public final class ViewerSession {

    public enum Switch {
        NONE,
        OUT,
        IN
    }

    private volatile Switch phase = Switch.NONE;
    private volatile int pendingPage;
    private volatile long switchStart;
    private volatile int switchSerial;
    private final Tweens tweens = new Tweens();

    private volatile int page;
    private volatile int renderedPage = -1;
    private volatile long shownAt;
    private volatile int hoveredRow = -1;
    private volatile long lastRefresh;
    private volatile long lastClick;
    private volatile double depth = -1.0D;
    private volatile double offsetX;
    private volatile double offsetY;

    public void aim(double depth, double offsetX, double offsetY) {
        this.depth = depth;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
    }

    public double depth() {
        return depth;
    }

    public double offsetX() {
        return offsetX;
    }

    public double offsetY() {
        return offsetY;
    }

    public Switch phase() {
        return phase;
    }

    public void phase(Switch phase) {
        this.phase = phase;
    }

    public int pendingPage() {
        return pendingPage;
    }

    public void pendingPage(int pendingPage) {
        this.pendingPage = pendingPage;
    }

    public long switchStart() {
        return switchStart;
    }

    public void switchStart(long switchStart) {
        this.switchStart = switchStart;
    }

    public int switchSerial() {
        return switchSerial;
    }

    public void begin(Switch phase) {
        this.phase = phase;
        switchStart = -1L;
        switchSerial++;
    }

    Tweens tweens() {
        return tweens;
    }

    public int page() {
        return page;
    }

    public void page(int page) {
        this.page = page;
    }

    public int renderedPage() {
        return renderedPage;
    }

    public void renderedPage(int renderedPage) {
        this.renderedPage = renderedPage;
    }

    public long shownAt() {
        return shownAt;
    }

    public void shownAt(long shownAt) {
        this.shownAt = shownAt;
    }

    public int hoveredRow() {
        return hoveredRow;
    }

    public void hoveredRow(int hoveredRow) {
        this.hoveredRow = hoveredRow;
    }

    public long lastRefresh() {
        return lastRefresh;
    }

    public void lastRefresh(long lastRefresh) {
        this.lastRefresh = lastRefresh;
    }

    public long lastClick() {
        return lastClick;
    }

    public void lastClick(long lastClick) {
        this.lastClick = lastClick;
    }
}
