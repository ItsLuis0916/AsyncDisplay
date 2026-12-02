package dev.luis.asyncDisplay.interact;

public record PageLine(String text,
                       String hoverText,
                       int line,
                       double offsetX,
                       double offsetY,
                       double offsetZ,
                       double scale,
                       double halfWidth,
                       double hoverScale,
                       double hitOffsetY,
                       double hitHalfHeight,
                       Boolean hoverable,
                       boolean fixed,
                       String click,
                       String hoverGroup) {

    public PageLine {
        text = text == null ? "" : text;
        line = Math.max(0, line);
    }

    public boolean hasClick() {
        return click != null && !click.isBlank();
    }

    public boolean sharesHover(PageLine other) {
        return other != null && hoverGroup != null && !hoverGroup.isBlank() && hoverGroup.equals(other.hoverGroup);
    }

    public boolean hasHoverText() {
        return hoverText != null && !hoverText.isBlank();
    }

    public String textFor(boolean hover) {
        return hover && hasHoverText() ? hoverText : text;
    }

    public double ownScale() {
        return scale > 0.0D ? scale : 1.0D;
    }
}
