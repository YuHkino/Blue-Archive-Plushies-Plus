package dev.bapp.core;

import java.util.random.RandomGenerator;

/** Session-only timers, shared across equipment slots and designs. Times are game ticks. */
public final class VoiceSchedule {
    private static final long TICKS_PER_SECOND = 20L;
    private static final long ENCOUNTER_RESET_TICKS = 5 * TICKS_PER_SECOND;
    private static final long ENCOUNTER_COOLDOWN_TICKS = 45 * TICKS_PER_SECOND;
    private static final long MEAL_COOLDOWN_TICKS = 30 * TICKS_PER_SECOND;
    private static final long QUIET_PERIOD_TICKS = 10 * TICKS_PER_SECOND;

    /** Inclusive idle interval bounds, in seconds. */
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
                            : now + TICKS_PER_SECOND * random.nextInt(rate.min, rate.max + 1);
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
            if (now - lastSeen >= ENCOUNTER_RESET_TICKS) {
                nearby = false;
            }
            return false;
        }
        lastSeen = now;
        boolean trigger = eligible && !nearby && now >= nextEncounter && now >= quietUntil;
        nearby = true;
        if (trigger) {
            nextEncounter = now + ENCOUNTER_COOLDOWN_TICKS;
        }
        return trigger;
    }

    public boolean meal(long now) {
        if (now < nextMeal || now < quietUntil || nearby) {
            return false;
        }
        nextMeal = now + MEAL_COOLDOWN_TICKS;
        return true;
    }

    public void played(long now) {
        quietUntil = now + QUIET_PERIOD_TICKS;
    }
}
