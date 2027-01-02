package dev.bapp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;

/**
 * Immutable for the lifetime of this packaged catalogue. The filter sentinel has no assignments.
 */
public final class TabletAcademies {
    public static final String ANY = "any";
    public static final String OTHER = "other";

    public record Academy(String id, String name, int order, int color) {
        public Component label() {
            return Component.translatable(name);
        }
    }

    private static final Map<String, Academy> DEFINITIONS = load();
    public static final List<Academy> OPTIONS =
            DEFINITIONS.values().stream()
                    .sorted(Comparator.comparingInt(Academy::order).thenComparing(Academy::id))
                    .toList();

    private TabletAcademies() {}

    public static Academy get(String id) {
        Academy entry = DEFINITIONS.get(id);
        if (entry == null) {
            throw new IllegalArgumentException("Unknown academy: " + id);
        }
        return entry;
    }

    private static Map<String, Academy> load() {
        var entries = new LinkedHashMap<String, Academy>();
        entries.put(ANY, new Academy(ANY, Bapp.ID + ".album.any", -1, 0));
        read(entries, "/bapp/academy_defaults.json", true);
        read(entries, "/bapp/academies.json", false);
        return Map.copyOf(entries);
    }

    private static void read(Map<String, Academy> entries, String path, boolean builtIn) {
        try (var stream = TabletAcademies.class.getResourceAsStream(path)) {
            if (stream == null) {
                if (builtIn) {
                    throw new IllegalStateException("Missing " + path);
                }
                return;
            }
            JsonObject data =
                    JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            if (!data.keySet().equals(Set.of("version", "academies"))
                    || !data.get("version").toString().equals("1")) {
                throw new IllegalArgumentException("Invalid academy format: " + path);
            }
            var rows = data.getAsJsonArray("academies");
            if (rows.size() > 128) {
                throw new IllegalArgumentException("Too many academies: " + path);
            }
            for (JsonElement element : rows) {
                JsonObject row = element.getAsJsonObject();
                Academy entry = parse(row, builtIn);
                if (entries.putIfAbsent(entry.id(), entry) != null) {
                    throw new IllegalArgumentException("Duplicate academy: " + entry.id());
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException(path, error);
        }
    }

    private static Academy parse(JsonObject row, boolean builtIn) {
        if (!Set.of("id", "name", "order", "color").containsAll(row.keySet())) {
            throw new IllegalArgumentException("Unknown academy field: " + row);
        }
        String id = row.get("id").getAsString();
        String prefix = builtIn ? Bapp.ID + ".album." : "academy." + Bapp.ID + ".";
        if (!id.matches("[a-z][a-z0-9_]{0,47}")
                || !(prefix + id).equals(row.get("name").getAsString())) {
            throw new IllegalArgumentException("Invalid academy: " + id);
        }
        String order = row.has("order") ? row.get("order").toString() : "500";
        if (!order.matches("[0-9]{1,4}") && !(builtIn && order.equals("10000"))) {
            throw new IllegalArgumentException("Invalid academy order: " + id);
        }
        int color = 0;
        if (row.has("color")) {
            String hex = row.get("color").getAsString();
            if (!hex.matches("#[a-fA-F0-9]{6}")) {
                throw new IllegalArgumentException("Invalid academy color: " + id);
            }
            color = 0xff000000 | Integer.parseInt(hex.substring(1), 16);
        }
        return new Academy(id, prefix + id, Integer.parseInt(order), color);
    }
}
