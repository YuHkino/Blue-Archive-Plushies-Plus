package dev.bapp;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Registration is permanent; visibility in new acquisition paths is not. */
public final class RoleLifecycle {
    private RoleLifecycle() {}

    private enum State {
        ACTIVE,
        HIDDEN,
        RETIRED,
        LEGACY
    }

    private static final Map<String, State> states = new LinkedHashMap<>();
    private static final Map<String, Integer> revisions = new HashMap<>();
    private static final String PROTOCOL_PREFIX = "10-";
    private static String protocol;

    static String protocol() {
        return Objects.requireNonNull(protocol);
    }

    static void bindUnlocks(String rules) {
        protocol =
                PROTOCOL_PREFIX
                        + UUID.nameUUIDFromBytes(
                                (protocol() + ";" + rules).getBytes(StandardCharsets.UTF_8));
    }

    private static List<String> available = List.of();

    static Set<String> load(Set<String> catalogue) throws IOException {
        try (var input = RoleLifecycle.class.getResourceAsStream("/bapp/lifecycle.json")) {
            var data =
                    JsonParser.parseReader(
                                    new InputStreamReader(
                                            Objects.requireNonNull(input), StandardCharsets.UTF_8))
                            .getAsJsonObject();
            if (data.get("version").getAsInt() != 1) {
                throw new IOException("Unsupported lifecycle");
            }
            for (var pair : data.getAsJsonObject("roles").entrySet()) {
                var row = pair.getValue().getAsJsonObject();
                String id = pair.getKey();
                State state =
                        State.valueOf(row.get("state").getAsString().toUpperCase(Locale.ROOT));
                if (catalogue.contains(id) == (state == State.LEGACY)
                        || row.get("revision").getAsInt() < 1) {
                    throw new IOException("Inconsistent lifecycle for " + id);
                }
                states.put(id, state);
                revisions.put(id, row.get("revision").getAsInt());
            }
        }
        if (!states.keySet().containsAll(catalogue)) {
            throw new IOException("Missing lifecycle entries");
        }
        available = catalogue.stream().filter(RoleLifecycle::active).toList();
        if (available.isEmpty()) {
            throw new IOException("No active designs");
        }
        var all = new LinkedHashSet<>(catalogue);
        all.addAll(states.keySet());
        // Recipe buttons and search hints transmit ordered indices, not registry names.
        var manifest = new StringBuilder();
        for (String id : all) {
            manifest.append(id)
                    .append(':')
                    .append(states.get(id))
                    .append(':')
                    .append(revisions.get(id))
                    .append(';');
        }
        protocol =
                PROTOCOL_PREFIX
                        + UUID.nameUUIDFromBytes(
                                manifest.toString().getBytes(StandardCharsets.UTF_8));
        return all;
    }

    static CompoundTag history() {
        var roles = new CompoundTag();
        states.forEach(
                (id, state) -> {
                    var row = new CompoundTag();
                    row.putString("state", state.name());
                    row.putInt("revision", revisions.get(id));
                    roles.put(id, row);
                });
        return roles;
    }

    static void validateHistory(CompoundTag roles) {
        for (String id : roles.getAllKeys()) {
            var old = roles.getCompound(id);
            State before;
            try {
                before = State.valueOf(old.getString("state"));
            } catch (IllegalArgumentException invalid) {
                throw new IllegalStateException("Invalid saved role " + id, invalid);
            }
            var now = states.get(id);
            if (now == null
                    || !old.contains("revision", Tag.TAG_INT)
                    || old.getInt("revision") < 1
                    || old.getInt("revision") > revisions.get(id)
                    || before == State.LEGACY && now != State.LEGACY
                    || before == State.RETIRED && now != State.RETIRED && now != State.LEGACY) {
                throw new IllegalStateException(
                        "Missing, reactivated or downgraded historical role " + id);
            }
        }
    }

    public static boolean interactive(String id) {
        return states.containsKey(id) && !legacy(id);
    }

    public static List<String> designs() {
        return available;
    }

    public static boolean active(String id) {
        return states.get(id) == State.ACTIVE;
    }

    public static boolean legacy(String id) {
        return states.get(id) == State.LEGACY;
    }
}
