package dev.luis.asyncDisplay.animation;

import java.util.Locale;

public enum Easing {

    LINEAR {
        @Override
        public double apply(double t) {
            return t;
        }
    },
    EASE_IN {
        @Override
        public double apply(double t) {
            return t * t;
        }
    },
    EASE_OUT {
        @Override
        public double apply(double t) {
            return 1.0D - (1.0D - t) * (1.0D - t);
        }
    },
    EASE_IN_OUT {
        @Override
        public double apply(double t) {
            return t < 0.5D ? 2.0D * t * t : 1.0D - Math.pow(-2.0D * t + 2.0D, 2.0D) / 2.0D;
        }
    },
    EASE_IN_CUBIC {
        @Override
        public double apply(double t) {
            return t * t * t;
        }
    },
    EASE_OUT_CUBIC {
        @Override
        public double apply(double t) {
            return 1.0D - Math.pow(1.0D - t, 3.0D);
        }
    },
    EASE_IN_OUT_CUBIC {
        @Override
        public double apply(double t) {
            return t < 0.5D ? 4.0D * t * t * t : 1.0D - Math.pow(-2.0D * t + 2.0D, 3.0D) / 2.0D;
        }
    },
    EASE_OUT_BACK {
        @Override
        public double apply(double t) {
            double c1 = 1.70158D;
            double c3 = c1 + 1.0D;
            return 1.0D + c3 * Math.pow(t - 1.0D, 3.0D) + c1 * Math.pow(t - 1.0D, 2.0D);
        }
    },
    EASE_OUT_ELASTIC {
        @Override
        public double apply(double t) {
            if (t <= 0.0D) return 0.0D;
            if (t >= 1.0D) return 1.0D;
            double c4 = (2.0D * Math.PI) / 3.0D;
            return Math.pow(2.0D, -10.0D * t) * Math.sin((t * 10.0D - 0.75D) * c4) + 1.0D;
        }
    },
    EASE_OUT_BOUNCE {
        @Override
        public double apply(double t) {
            double n1 = 7.5625D;
            double d1 = 2.75D;
            if (t < 1.0D / d1) {
                return n1 * t * t;
            } else if (t < 2.0D / d1) {
                double x = t - 1.5D / d1;
                return n1 * x * x + 0.75D;
            } else if (t < 2.5D / d1) {
                double x = t - 2.25D / d1;
                return n1 * x * x + 0.9375D;
            }
            double x = t - 2.625D / d1;
            return n1 * x * x + 0.984375D;
        }
    };

    public abstract double apply(double t);

    public boolean overshoots() {
        return this == EASE_OUT_BACK || this == EASE_OUT_ELASTIC || this == EASE_OUT_BOUNCE;
    }

    public double clamped(double t) {
        if (t <= 0.0D) return 0.0D;
        if (t >= 1.0D) return 1.0D;
        return apply(t);
    }

    public static Easing parse(String raw, Easing fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (Easing easing : values()) {
            if (easing.name().equals(normalized)) return easing;
        }
        return fallback;
    }
}
