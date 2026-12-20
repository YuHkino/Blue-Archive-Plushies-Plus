package dev.bapp.core;

/**
 * A held, volume-preserving squash with no turn. It compresses monotonically to
 * its lowest point, stays there while held, then settles slowly on release.
 * Idle uses -1 because game tick zero is a valid start.
 */
public record Press(long start, long stop) {
    public static final int ATTACK_TICKS = 6;
    public static final int RELEASE_TICKS = 9;
    private static final double DEPTH = .27;
    public static final Press IDLE = new Press(-1, -1);
    public static final Pose REST = new Pose(1, 1);
    public record Pose(float height, float width) {}

    public boolean holding() { return start >= 0 && stop < 0; }
    public Press stopping(long tick) { return holding() ? new Press(start, tick) : this; }

    private static double ease(double t) {
        return .5 - .5 * Math.cos(Math.PI * Math.clamp(t, 0, 1));
    }

    /** While held the attack stays at full strength; after release the eased depth returns to zero. */
    public Pose squash(long tick, float partial) {
        if (start < 0) return REST;
        double age = Math.max(0, tick - start + (double)partial);
        if (stop >= 0) age = Math.min(age, Math.max(0, stop - start) + partial);
        double tail = stop < 0 ? 0 : Math.max(0, tick - stop + (double)partial);
        double height = 1 - DEPTH * ease(age / ATTACK_TICKS) * (1 - ease(tail / RELEASE_TICKS));
        return new Pose((float)height, (float)(1 / Math.sqrt(height)));
    }
}
