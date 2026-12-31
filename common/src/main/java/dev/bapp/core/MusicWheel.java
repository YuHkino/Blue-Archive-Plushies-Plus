package dev.bapp.core;

import java.util.*;

/** Stable choices, independent of the screen, item and player inventory. */
public final class MusicWheel {
    public static final int DEFAULT_CAPACITY = 8;
    public static final String DEFAULT = "default";

    public enum Playback {
        ONCE,
        MUSIC_LOOP
    }

    /** Only an explicit wildcard is universal. An empty target list is a data error. */
    public record Action(String id, Set<String> targets, Playback playback, MotionClip clip) {
        public Action(String id, Set<String> targets, MotionClip clip) {
            this(id, targets, Playback.ONCE, clip);
        }

        public Action {
            targets = Set.copyOf(targets);
            playback =
                    playback == null
                            ? (id.equals(DEFAULT) ? Playback.MUSIC_LOOP : Playback.ONCE)
                            : playback;
            if (!id.matches("[a-z0-9_-]{1,128}")
                    || targets.isEmpty()
                    || targets.stream()
                            .anyMatch(t -> !t.equals("*") && !t.matches("[a-z0-9_-]{1,128}"))
                    || targets.contains("*") && targets.size() != 1) {
                throw new IllegalArgumentException("Invalid action or targets: " + id);
            }
            if (id.equals(DEFAULT) != (clip == null)
                    || id.equals(DEFAULT) && playback != Playback.MUSIC_LOOP) {
                throw new IllegalArgumentException("Invalid built-in action");
            }
            if (clip != null && clip.hasParts() && targets.contains("*")) {
                throw new IllegalArgumentException("Part bindings require explicit targets");
            }
        }

        public boolean applies(String target) {
            return targets.contains("*") || targets.contains(target);
        }

        public boolean oneShot() {
            return playback == Playback.ONCE;
        }

        public boolean musicLoop() {
            return playback == Playback.MUSIC_LOOP;
        }

        public OptionalDouble time(Dance music, long start, long tick, float partial) {
            if (clip == null) {
                return OptionalDouble.empty();
            }
            return oneShot()
                    ? clip.time(start, tick, partial)
                    : clip.loopTime(music, tick, partial);
        }
    }

    private static final Action BUILTIN =
            new Action(DEFAULT, Set.of("*"), Playback.MUSIC_LOOP, null);
    private final Map<String, Action> actions = new LinkedHashMap<>();

    public MusicWheel(List<Action> additions) {
        actions.put(DEFAULT, BUILTIN);
        for (var action : additions) {
            if (actions.putIfAbsent(action.id(), action) != null) {
                throw new IllegalArgumentException("Duplicate action: " + action.id());
            }
        }
    }

    public Action resolve(String target, String saved) {
        Action found = actions.get(saved);
        return found != null && found.applies(target) ? found : BUILTIN;
    }

    public record Layout(List<Action> ring, List<Action> more) {
        public Layout {
            ring = List.copyOf(ring);
            more = List.copyOf(more);
        }

        public int slots() {
            return ring.size() + (more.isEmpty() ? 0 : 1);
        }

        /** Screen coordinates. Twelve o'clock is zero, clockwise. Last slot may mean more. */
        public int hit(double x, double y, double inner, double outer) {
            double radius = Math.hypot(x, y);
            if (!(radius > inner && radius <= outer)) {
                return -1;
            }
            return Math.floorMod(
                    (int) Math.round(Math.atan2(x, -y) * slots() / (2 * Math.PI)), slots());
        }
    }

    public Layout layout(String target, int capacity) {
        if (capacity < 2) {
            throw new IllegalArgumentException("Need room for default and more");
        }
        var available = actions.values().stream().filter(a -> a.applies(target)).toList();
        int split = available.size() <= capacity ? available.size() : capacity - 1;
        return new Layout(available.subList(0, split), available.subList(split, available.size()));
    }
}
