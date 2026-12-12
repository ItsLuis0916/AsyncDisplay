package dev.luis.asyncDisplay.profile;

public record ProfileLayout(double npcAcross, double cardAcross, double cardBottom, double cardScale, double cardWidth,
                            double cardHeight, double backLeft, double backWidth, double lineHeight) {

    public enum Mode {
        SIDE,
        STACKED
    }

    public static final double BODY_WIDTH = 1.0D;
    public static final double BODY_HEIGHT = 1.8D;

    public static ProfileLayout of(Mode mode, int lines, double widest, double back, double pixel, double line,
                                   double boardScale, double textScale, double npcScale, double sideGap,
                                   double bottomGap, double npcGap, double floor, double listTop) {
        double bottom = mode == Mode.SIDE ? floor + bottomGap : floor + BODY_HEIGHT * npcScale + npcGap;
        double wanted = boardScale * textScale;
        double fit = (listTop - bottom) / (Math.max(1, lines) * line);
        double scale = Math.max(Math.min(wanted, boardScale), Math.min(wanted, fit));
        double width = widest * pixel * scale;
        double backWidth = back * pixel * scale;
        double npcAcross = 0.0D;
        double cardAcross = 0.0D;
        if (mode == Mode.SIDE) {
            double body = BODY_WIDTH * npcScale;
            double total = body + sideGap + width;
            npcAcross = -total / 2.0D + body / 2.0D;
            cardAcross = total / 2.0D - width / 2.0D;
        }
        double backLeft = mode == Mode.SIDE ? cardAcross - width / 2.0D : cardAcross - backWidth / 2.0D;
        return new ProfileLayout(npcAcross, cardAcross, bottom, scale, width, lines * line * scale, backLeft,
                backWidth, line * scale);
    }

    public boolean onBack(double across, double up, double padding) {
        double fromLeft = across + cardAcross - backLeft;
        return fromLeft >= -padding && fromLeft <= backWidth + padding && up >= -padding && up <= lineHeight + padding;
    }
}
