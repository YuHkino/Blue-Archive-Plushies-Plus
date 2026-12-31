package dev.bapp.core;

/** Integer units avoid losing progress when switching slots. One point = 120 units. */
public final class Bond {
    private Bond() {}

    public static final int UNIT = 120, MAX = 2000 * UNIT;

    public enum Mode {
        HELD(4),
        WORN(4),
        HOTBAR(2),
        NEARBY(1);
        public final int units;

        Mode(int units) {
            this.units = units;
        }
    }

    public static int level(int units) {
        return units >= MAX
                ? 5
                : units >= 900 * UNIT ? 4 : units >= 350 * UNIT ? 3 : units >= 100 * UNIT ? 2 : 1;
    }

    public static int next(int units) {
        return switch (level(units)) {
            case 1 -> 100;
            case 2 -> 350;
            case 3 -> 900;
            default -> 2000;
        };
    }

    public static int add(int units, int amount) {
        return (int) Math.clamp((long) units + amount, 0, MAX);
    }

    public static double distance(double blocks) {
        return Double.isFinite(blocks) && blocks >= 0 && blocks <= 64 ? blocks : 0;
    }
}
