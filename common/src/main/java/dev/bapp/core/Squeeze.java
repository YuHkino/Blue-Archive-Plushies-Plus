package dev.bapp.core;

/** Seconds and model-space units only. No dependencies on game ticks, mappings or a loader. */
public final class Squeeze {
    public enum Kind {
        PRESS,
        LEFT,
        RIGHT
    }

    public static final double SETTLE = 1.46;

    public record Pose(float height, float radians) {}

    public static final Pose REST = new Pose(1, 0);

    public static Kind choose(int roll) {
        return switch (roll) {
            case 0 -> Kind.LEFT;
            case 1 -> Kind.RIGHT;
            default -> Kind.PRESS;
        };
    }

    private static double ease(double t) {
        return .5 - .5 * Math.cos(Math.PI * Math.clamp(t, 0, 1));
    }

    /** Negative release time means the use button remains pressed. */
    public static Pose sample(Kind kind, double held, double released) {
        if (held <= 0 || released >= SETTLE) {
            return REST;
        }
        double t = Math.max(0, released);
        if (kind == Kind.PRESS) {
            double wave = Math.exp(-5 * t) * (Math.cos(15 * t) + Math.sin(15 * t) / 3);
            return new Pose((float) (1 - .34 * ease(held / .56) * wave), 0);
        }
        double wave =
                Math.exp(-2.75 * t)
                        * (Math.cos(12 * t) + 2.75 / 12 * Math.sin(12 * t))
                        * (1 - ease((t - 1.12) / .34));
        return new Pose(1, (float) ((kind == Kind.LEFT ? -.270 : .270) * ease(held / .52) * wave));
    }

    /** Lower edge stays anchored. All parts use the same continuous bend field. */
    public record Bend(float sin, float cos) {
        public static Bend of(float angle) {
            return new Bend((float) Math.sin(angle), (float) Math.cos(angle));
        }

        public float weight(float y) {
            return Math.clamp((y - .085f) / .375f, 0, 1);
        }

        public float x(float x, float y) {
            float w = weight(y);
            return x * (1 + (cos - 1) * w) - sin * (Math.max(y - .46f, 0) + .107f * w * w);
        }

        public float y(float x, float y) {
            float w = weight(y);
            return y + x * sin * w * w + (cos - 1) * (Math.max(y - .46f, 0) + .072f * w * w);
        }
    }
}
