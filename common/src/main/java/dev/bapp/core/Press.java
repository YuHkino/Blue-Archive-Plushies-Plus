package dev.bapp.core;

/**
 * A held, volume-preserving squash with no turn. The handheld PRESS waveform is the single source
 * of truth for both the attack and the damped rebound. Idle uses -1 because game tick zero is a
 * valid start.
 */
public record Press(long start, long stop) {
    /** Upper bound on the handheld spring's settle time, rounded up to whole ticks. */
    public static final int RELEASE_TICKS = (int) Math.ceil(Squeeze.SETTLE * 20);

    public static final Press IDLE = new Press(-1, -1);
    public static final Pose REST = new Pose(1, 1);

    public record Pose(float height, float width) {}

    public boolean holding() {
        return start >= 0 && stop < 0;
    }

    public Press stopping(long tick) {
        return holding() ? new Press(start, tick) : this;
    }

    /**
     * Holding freezes the spring at its current compression. Releasing keeps the attack amplitude
     * reached so far and runs the same damped oscillation as {@link Squeeze#sample}: an overshoot
     * into stretch, a recoil, then rest.
     */
    public Pose squash(long tick, float partial) {
        if (start < 0) {
            return REST;
        }
        double age = Math.max(0, tick - start + (double) partial);
        double held = stop < 0 ? age : Math.max(0, stop - start);
        double released = stop < 0 ? -1 : Math.max(0, tick - stop + (double) partial);
        float height = Squeeze.sample(Squeeze.Kind.PRESS, held / 20, released / 20).height();
        return new Pose((float) height, (float) (1 / Math.sqrt(height)));
    }
}
