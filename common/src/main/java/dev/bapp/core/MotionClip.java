package dev.bapp.core;

import java.util.*;

/** Linear clip. A root moves the whole model, child tracks override disjoint parts. */
public record MotionClip(double seconds, Track root, List<Part> parts) {
    public record Vec(double x, double y, double z) {
        public Vec {
            if (!Double.isFinite(x)
                    || !Double.isFinite(y)
                    || !Double.isFinite(z)
                    || Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) > 4096) {
                throw new IllegalArgumentException("Invalid vector");
            }
        }

        Vec mix(Vec end, double weight) {
            return new Vec(
                    x + (end.x - x) * weight, y + (end.y - y) * weight, z + (end.z - z) * weight);
        }
    }

    public record Key(double time, Vec value) {
        public Key {
            if (!Double.isFinite(time) || time < 0 || value == null) {
                throw new IllegalArgumentException("Invalid key");
            }
        }
    }

    public record Pose(Vec pivot, Vec position, Vec rotation, Vec scale) {}

    public record Track(Vec pivot, List<Key> position, List<Key> rotation, List<Key> scale) {
        public Track {
            Objects.requireNonNull(pivot);
            position = List.copyOf(position);
            rotation = List.copyOf(rotation);
            scale = List.copyOf(scale);
            for (var key : scale) {
                Vec v = key.value;
                if (v.x <= 0 || v.y <= 0 || v.z <= 0) {
                    throw new IllegalArgumentException("Invalid scale");
                }
            }
        }

        private int keyCount() {
            return position.size() + rotation.size() + scale.size();
        }

        private void validate(double duration) {
            for (var keys : List.of(position, rotation, scale)) {
                double previous = -1;
                for (var key : keys) {
                    if (key.time <= previous || key.time > duration) {
                        throw new IllegalArgumentException("Bad key order or duration");
                    }
                    previous = key.time;
                }
            }
        }

        public Pose sample(double time) {
            return new Pose(
                    pivot,
                    at(position, time, ZERO),
                    at(rotation, time, ZERO),
                    at(scale, time, ONE));
        }
    }

    /**
     * Render thread only. Same immutable track and exact clip time, never entity or world state.
     */
    public static final class Samples {
        private static final int LIMIT = 256;

        private static final class Last {
            double time;
            Pose pose;
        }

        private final IdentityHashMap<Track, Last> recent = new IdentityHashMap<>();

        public Pose get(Track track, double time) {
            Last slot = recent.get(track);
            if (slot == null) {
                if (recent.size() >= LIMIT) {
                    return track.sample(time);
                }
                recent.put(track, slot = new Last());
            } else if (slot.time == time) {
                return slot.pose;
            }
            slot.pose = track.sample(time);
            slot.time = time;
            return slot.pose;
        }

        public void clear() {
            recent.clear();
        }
    }

    public record Part(int first, int end, Track track) {}

    public MotionClip {
        if (!(seconds > 0 && seconds <= 120)) {
            throw new IllegalArgumentException("Invalid duration");
        }
        root.validate(seconds);
        parts = List.copyOf(parts);
        if (parts.size() > 1024
                || root.keyCount() + parts.stream().mapToLong(p -> p.track.keyCount()).sum()
                        > 10000) {
            throw new IllegalArgumentException("Motion exceeds part or key budget");
        }
        int next = 0;
        for (Part part : parts) {
            if (part.first < next || part.end <= part.first) {
                throw new IllegalArgumentException("Invalid part range");
            }
            part.track.validate(seconds);
            next = part.end;
        }
    }

    public boolean hasParts() {
        return !parts.isEmpty();
    }

    /** Empty outside the active clip. The caller owns the transition to the ordinary dance. */
    public OptionalDouble time(Dance clock, long tick, float partial) {
        if (clock.beat() <= 0 || clock.stop() >= 0 && tick >= clock.stop()) {
            return OptionalDouble.empty();
        }
        return time(clock.start(), tick, partial);
    }

    /** Sample a one-shot clip from an explicit server-authoritative start tick. */
    public OptionalDouble time(long start, long tick, float partial) {
        double elapsed = (tick - start + (double) partial) / 20;
        if (elapsed < 0 || elapsed >= seconds) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(elapsed);
    }

    /** Sample a music clip repeatedly until the music source stops. */
    public OptionalDouble loopTime(Dance clock, long tick, float partial) {
        if (clock.beat() <= 0 || clock.stop() >= 0 && tick >= clock.stop()) {
            return OptionalDouble.empty();
        }
        double elapsed = (tick - clock.start() + (double) partial) / 20;
        if (elapsed < 0) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(elapsed % seconds);
    }

    private static final Vec ZERO = new Vec(0, 0, 0), ONE = new Vec(1, 1, 1);

    private static Vec at(List<Key> keys, double time, Vec neutral) {
        if (keys.isEmpty()) {
            return neutral;
        }
        if (time < keys.getFirst().time) {
            return neutral;
        }
        int lo = 0, hi = keys.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (keys.get(mid).time <= time) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        if (lo == 0) {
            return keys.getFirst().value;
        }
        var left = keys.get(lo - 1);
        if (lo == keys.size()) {
            return left.value;
        }
        var right = keys.get(lo);
        return left.value.mix(right.value, (time - left.time) / (right.time - left.time));
    }
}
