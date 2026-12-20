package dev.bapp.core;

import java.util.*;

public final class FeedbackPolicy {
    private final Map<List<String>,Deque<String>> bags = new HashMap<>();
    private final Map<List<String>,String> previous = new HashMap<>();
    private long next;

    public static boolean particle(long ticks, int delay, int count) {
        return delay > 0 && ticks % delay == 0 && count < 12;
    }

    public boolean allow(long ticks, boolean playing, boolean rescue) {
        return rescue || (ticks >= next && !playing);
    }

    public void started(long ticks, boolean rescue) { next = ticks + (rescue ? 38 : 24); }

    // Identical pools share one cycle, including when swapping outfits.
    public String take(List<String> pool) {
        var bag = bags.computeIfAbsent(pool,ignored -> new ArrayDeque<>());
        if (bag.isEmpty()) {
            var cycle = new ArrayList<>(pool);
            Collections.shuffle(cycle);
            if (cycle.size()>1 && cycle.getFirst().equals(previous.get(pool))) Collections.swap(cycle,0,1);
            bag.addAll(cycle);
        }
        String clip = bag.removeFirst();
        previous.put(pool,clip);
        return clip;
    }
}
