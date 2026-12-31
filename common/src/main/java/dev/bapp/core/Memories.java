package dev.bapp.core;

import java.util.List;

/** Derived from personal history, never from the doll's lifetime totals. */
public final class Memories {
    private Memories() {}

    public enum Group {
        DAILY,
        ADVENTURE,
        PROTECTION,
        GIFT,
        MILESTONE,
        OTHER
    }

    public static Group group(String key) {
        return switch (key) {
            case "met",
                    "sewn",
                    "buff",
                    "variant",
                    "hug",
                    "wear",
                    "music",
                    "party",
                    "pin",
                    "nap",
                    "trade",
                    "wolf" ->
                    Group.DAILY;
            case "nether", "end", "flight", "dragon", "wither", "end_city", "snow" ->
                    Group.ADVENTURE;
            case "charge", "rescue", "five", "same_day", "returned", "void" -> Group.PROTECTION;
            case "gift", "reunion" -> Group.GIFT;
            case "close", "hour1", "hour10", "hour100", "km1", "km10", "km100" -> Group.MILESTONE;
            default -> Group.OTHER;
        };
    }

    private static final List<Integer> DAYS = List.of(7, 30, 100);

    public static List<Integer> anniversaries(long met, long today) {
        if (met < 1 || today < met) {
            return List.of();
        }
        return DAYS.stream().filter(day -> today - met >= day - 1).toList();
    }
}
