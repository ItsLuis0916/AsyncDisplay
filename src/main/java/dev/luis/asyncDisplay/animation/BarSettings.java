package dev.luis.asyncDisplay.animation;

public final class BarSettings {

    private BarMode mode = BarMode.BAR;
    private double offsetY = -0.35D;

    private double halfWidth = 0.5D;

    private BarGrow grow = BarGrow.RIGHT;

    private boolean followFrameColor = true;

    private double offsetX = 0.0D;

    private double thickness = 1.0D;

    private double length = 1.0D;

    private boolean textShadow = false;

    private boolean animate = true;

    private int row = -1;

    private String background = "<#4D4D4D><st>                    </st>";
    private String foreground = "<#B716FA><st>                    </st>";

    private String backdrop = "transparent";

    private int dotCount = 10;

    private String dotSymbol = "⏺";
    private String dotSeparator = " ";
    private String dotShownColor = "<#B716FA>";
    private String dotPendingColor = "<dark_gray>";

    public BarMode mode() {
        return mode;
    }

    public void setMode(BarMode mode) {
        this.mode = mode == null ? BarMode.NONE : mode;
    }

    public double offsetY() {
        return offsetY;
    }

    public double halfWidth() {
        return halfWidth;
    }

    public void setHalfWidth(double halfWidth) {
        this.halfWidth = Math.max(0.0D, halfWidth);
    }

    public boolean followFrameColor() {
        return followFrameColor;
    }

    public void setFollowFrameColor(boolean followFrameColor) {
        this.followFrameColor = followFrameColor;
    }

    public BarGrow grow() {
        return grow;
    }

    public void setGrow(BarGrow grow) {
        this.grow = grow == null ? BarGrow.RIGHT : grow;
    }

    public double offsetX() {
        return offsetX;
    }

    public void setOffsetX(double offsetX) {
        this.offsetX = offsetX;
    }

    public int row() {
        return row;
    }

    public void setRow(int row) {
        this.row = Math.max(-1, row);
    }

    public double length() {
        return length;
    }

    public void setLength(double length) {
        this.length = Math.max(0.01D, length);
    }

    public boolean animate() {
        return animate;
    }

    public void setAnimate(boolean animate) {
        this.animate = animate;
    }

    public boolean textShadow() {
        return textShadow;
    }

    public void setTextShadow(boolean textShadow) {
        this.textShadow = textShadow;
    }

    public double thickness() {
        return thickness;
    }

    public void setThickness(double thickness) {
        this.thickness = Math.max(0.01D, thickness);
    }

    public void setOffsetY(double offsetY) {
        this.offsetY = offsetY;
    }

    public String background() {
        return background;
    }

    public void setBackground(String background) {
        this.background = background == null ? "" : background;
    }

    public String foreground() {
        return foreground;
    }

    public void setForeground(String foreground) {
        this.foreground = foreground == null ? "" : foreground;
    }

    public String backdrop() {
        return backdrop;
    }

    public void setBackdrop(String backdrop) {
        this.backdrop = backdrop == null ? "transparent" : backdrop;
    }

    public int dotCount() {
        return dotCount;
    }

    public void setDotCount(int dotCount) {
        this.dotCount = Math.max(1, dotCount);
    }

    public String dotSymbol() {
        return dotSymbol;
    }

    public void setDotSymbol(String dotSymbol) {
        this.dotSymbol = dotSymbol == null ? "⏺" : dotSymbol;
    }

    public String dotSeparator() {
        return dotSeparator;
    }

    public void setDotSeparator(String dotSeparator) {
        this.dotSeparator = dotSeparator == null ? " " : dotSeparator;
    }

    public String dotShownColor() {
        return dotShownColor;
    }

    public void setDotShownColor(String dotShownColor) {
        this.dotShownColor = dotShownColor == null ? "" : dotShownColor;
    }

    public String dotPendingColor() {
        return dotPendingColor;
    }

    public void setDotPendingColor(String dotPendingColor) {
        this.dotPendingColor = dotPendingColor == null ? "" : dotPendingColor;
    }
}
