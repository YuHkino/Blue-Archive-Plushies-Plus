package dev.bapp.core;

import java.util.*;

/** One world's optional playback snapshot. Keys never keep a player, device or world alive. */
public final class MusicSources {
    public static final int INTERVAL = 8, RANGE = 16;

    private record Point(double x, double y, double z, double rangeSquared, Dance clock) {}

    private record Seen(long tick, Dance clock) {}

    private final Map<Object, Seen> clocks = new WeakHashMap<>();
    private final Map<Long, List<Point>> nearby = new HashMap<>();

    private static long cell(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static int column(double x) {
        return (int) Math.floor(x / 16);
    }

    private long sampled = Long.MIN_VALUE;

    /** One refresh per interval, only while a listener is present. */
    public boolean refresh(long now) {
        if (now >= sampled && sampled != Long.MIN_VALUE && now - sampled < INTERVAL) {
            return false;
        }
        if (sampled == Long.MIN_VALUE || now < sampled || now - sampled > INTERVAL) {
            clocks.clear();
        } else {
            clocks.values().removeIf(seen -> seen.tick != sampled);
        }
        nearby.clear();
        sampled = now;
        return true;
    }

    public void playing(Object source, double x, double y, double z, int radius) {
        if (radius <= 0
                || Math.abs(x) > 30_000_000
                || Math.abs(z) > 30_000_000
                || !Double.isFinite(x)
                || !Double.isFinite(y)
                || !Double.isFinite(z)) {
            return;
        }
        int range = Math.min(radius, RANGE);
        Seen old = clocks.get(source);
        if (old != null && old.tick == sampled) {
            return;
        }
        Dance clock = old == null ? new Dance(sampled, 12, -1) : old.clock;
        clocks.put(source, new Seen(sampled, clock));
        Point point = new Point(x, y, z, range * range, clock);
        for (int cx = column(x - range); cx <= column(x + range); cx++) {
            for (int cz = column(z - range); cz <= column(z + range); cz++) {
                nearby.computeIfAbsent(cell(cx, cz), key -> new ArrayList<>()).add(point);
            }
        }
    }

    public Dance at(double x, double y, double z) {
        Dance selected = Dance.IDLE;
        double nearest = Double.POSITIVE_INFINITY;
        var points = nearby.get(cell(column(x), column(z)));
        if (points == null) {
            return selected;
        }
        for (Point p : points) {
            double dx = x - p.x, dy = y - p.y, dz = z - p.z;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= p.rangeSquared
                    && (d < nearest || d == nearest && p.clock.start() < selected.start())) {
                nearest = d;
                selected = p.clock;
            }
        }
        return selected;
    }
}
