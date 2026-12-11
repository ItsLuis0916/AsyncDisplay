package dev.luis.asyncDisplay.render;

public record CullBox(float width, float height) {

    public static final CullBox OFF = new CullBox(0.0F, 0.0F);

    private static final double CLIENT_PAD = 0.5D;

    public static CullBox of(double half, double bottom, double top, double factor, double margin) {
        if (!(half > 0.0D) || !(top > 0.0D) || !(factor > 0.0D) || bottom * factor < -CLIENT_PAD) return OFF;
        double reach = Math.max(Math.abs(bottom), Math.abs(top));
        double radius = Math.sqrt(half * half + reach * reach) * factor + Math.max(0.0D, margin);
        return new CullBox((float) (radius * 2.0D), (float) (top * factor + Math.max(0.0D, margin)));
    }

    public static CullBox fixed(double half, double top, double factor, double margin) {
        if (!(half > 0.0D) || !(top > 0.0D) || !(factor > 0.0D)) return OFF;
        double pad = Math.max(0.0D, margin);
        return new CullBox((float) ((half * factor + pad) * 2.0D), (float) (top * factor + pad));
    }

    public boolean on() {
        return width > 0.0F;
    }
}
