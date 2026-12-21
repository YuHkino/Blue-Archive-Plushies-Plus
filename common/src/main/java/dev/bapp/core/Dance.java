package dev.bapp.core;

/** A music source owns the clock. A plush has no animation age or random phase. */
public record Dance(long start, int beat, long stop) {
    public static final int TAIL_TICKS = 9;
    public static final Dance IDLE = new Dance(0, 0, -1);
    public static final Pose REST = new Pose(0, 1, 1);
    public record Pose(float degrees, float height, float width) {}
    public Dance stopping(long tick) { return new Dance(start, beat, tick); }

    private static double ease(double t) {
        return .5 - .5 * Math.cos(Math.PI * Math.clamp(t, 0, 1));
    }

    /** Settle from the sampled height once. Hand pressure is composed independently. */
    public static Pose pinned(float height,double elapsed) {
        if (elapsed>=5 || height==1) return REST;
        float h=(float)(1+(height-1)*(1-ease(elapsed/5)));
        return new Pose(0,h,(float)(1/Math.sqrt(h)));
    }

    public Pose sample(long tick, float partial) {
        if (beat <= 0) return REST;
        double tail = stop < 0 ? 0 : Math.max(0, tick - stop + (double)partial);
        if (tail >= TAIL_TICKS) return REST;
        double age = Math.max(0, tick - start + (double)partial);
        double settle = ease(tail / TAIL_TICKS);
        double strength = ease(age / 6) * (1 - settle);
        double phase = 2 * Math.PI * (age % beat) / beat;
        double height = 1 + strength * (.21 * Math.cos(phase) - .035 * Math.cos(2*phase) - .025);
        double turn = ((age - tail) % (5 * beat)) / (5 * beat);
        turn += (Math.round(turn) - turn) * settle;
        return new Pose((float)(360 * turn), (float)height, (float)(1 / Math.sqrt(height)));
    }
}
