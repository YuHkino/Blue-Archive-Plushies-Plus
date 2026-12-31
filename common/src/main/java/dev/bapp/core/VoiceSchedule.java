package dev.bapp.core;

import java.util.random.RandomGenerator;

/** Session-only timers, shared across equipment slots and designs. Times are game ticks. */
public final class VoiceSchedule {
    public enum Rate {
        OFF(0, 0),
        RARE(180, 300),
        NORMAL(90, 150),
        FREQUENT(30, 60);
        final int min, max;

        Rate(int min, int max) {
            this.min = min;
            this.max = max;
        }
    }

    private Rate rate = Rate.OFF;
    private long nextIdle, nextEncounter, nextMeal, quietUntil, lastSeen;
    private boolean nearby;

    public boolean idle(long now, Rate setting, RandomGenerator random) {
        if (setting != rate || now >= nextIdle) {
            boolean due = setting != Rate.OFF && setting == rate && !nearby && now >= quietUntil;
            rate = setting;
            nextIdle =
                    setting == Rate.OFF
                            ? Long.MAX_VALUE
                            : now + 20L * random.nextInt(rate.min, rate.max + 1);
            return due;
        }
        return false;
    }

    /** Require five clear seconds before another approach can count as a new encounter. */
    public boolean encounter(long now, boolean seen) {
        return encounter(now, seen, true);
    }

    /** Threats suppress chatter and meals even when no encounter clip can play. */
    public boolean encounter(long now, boolean seen, boolean eligible) {
        if (!seen) {
            if (now - lastSeen >= 100) nearby = false;
            return false;
        }
        lastSeen = now;
        boolean trigger = eligible && !nearby && now >= nextEncounter && now >= quietUntil;
        nearby = true;
        if (trigger) nextEncounter = now + 900;
        return trigger;
    }

    public boolean meal(long now) {
        if (now < nextMeal || now < quietUntil || nearby) return false;
        nextMeal = now + 600;
        return true;
    }

    public void played(long now) {
        quietUntil = now + 200;
    }
}
