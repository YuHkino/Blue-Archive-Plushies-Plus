package dev.bapp.core;

import java.util.*;

public final class FeedbackPolicy {
    private final Map<List<String>, Deque<String>> bags = new HashMap<>();
    private final Map<List<String>, String> previous = new HashMap<>();
    private long next;
    private String lastClip;
    private final Map<String, Long> cooldowns = new HashMap<>();

    /** One candidate per companion and scene. The caller supplies only playable events. */
    public record Candidate(
            String scene, boolean preferred, int priority, int delay, List<String> clips) {
        public Candidate {
            if (delay < 0 || scene.isBlank()) {
                throw new IllegalArgumentException("Invalid voice candidate");
            }
            clips = clips.stream().distinct().toList();
        }

        boolean rescue() {
            return scene.equals("rescue");
        }
    }

    public record Choice(Candidate candidate, String clip) {}

    public Optional<Choice> choose(long tick, boolean playing, List<Candidate> candidates) {
        Candidate best = null;
        for (var c : candidates) {
            if (c.clips.isEmpty() || !allow(tick, playing, c.rescue())) {
                continue;
            }
            if (!c.rescue() && tick < cooldowns.getOrDefault(c.scene, 0L)) {
                continue;
            }
            if (best == null || PRIORITY.compare(c, best) > 0) {
                best = c;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        String clip = take(best.clips);
        if (best.clips.size() > 1 && clip.equals(lastClip)) {
            clip = take(best.clips);
        }
        return Optional.of(new Choice(best, clip));
    }

    private static final Comparator<Candidate> PRIORITY =
            Comparator.comparing(Candidate::rescue)
                    .thenComparingInt(Candidate::priority)
                    .thenComparing(Candidate::preferred);

    public void started(long ticks, Choice choice) {
        var c = choice.candidate;
        started(ticks, c.rescue());
        lastClip = choice.clip;
        if (c.delay > 0) {
            cooldowns.put(c.scene, ticks + c.delay);
        }
    }

    public enum Density {
        LIGHT(12, 1),
        STANDARD(6, 1),
        LIVELY(2, 2);
        private final int delay, burst;

        Density(int delay, int burst) {
            this.delay = delay;
            this.burst = burst;
        }

        /** Vanilla interval multiplier: 0 = minimal, 1 = all, 2 = decreased. */
        public int allowance(long tick, int interval, int live, int limit) {
            if (interval <= 0 || tick % (delay * interval) != 0) {
                return 0;
            }
            return Math.clamp(limit - live, 0, burst);
        }
    }

    public boolean allow(long ticks, boolean playing, boolean rescue) {
        return rescue || (ticks >= next && !playing);
    }

    public void started(long ticks, boolean rescue) {
        next = ticks + (rescue ? 38 : 24);
    }

    // Identical pools share one cycle, including when swapping outfits.
    public String take(List<String> pool) {
        var bag = bags.computeIfAbsent(pool, ignored -> new ArrayDeque<>());
        if (bag.isEmpty()) {
            var cycle = new ArrayList<>(pool);
            Collections.shuffle(cycle);
            if (cycle.size() > 1 && cycle.getFirst().equals(previous.get(pool))) {
                Collections.swap(cycle, 0, 1);
            }
            bag.addAll(cycle);
        }
        String clip = bag.removeFirst();
        previous.put(pool, clip);
        return clip;
    }
}
