package dev.bapp.test;

import com.google.gson.*;
import dev.bapp.Bapp;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Independent oracle, never derived from runtime registries or the viewer plugin. */
record ExpectedCatalogue(List<String> ids, Map<String, String> parents, List<String> effects) {
    private static JsonElement input(String name) {
        try (var stream = ExpectedCatalogue.class.getResourceAsStream("/bapp/" + name + ".json")) {
            if (stream == null) {
                return null;
            }
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static ExpectedCatalogue read() {
        var ids = List.copyOf(input("plushies").getAsJsonObject().keySet());
        var roots = input("buffs").getAsJsonObject();
        var parents = new HashMap<String, String>();
        var effects = new LinkedHashSet<String>();
        for (String base : roots.keySet()) {
            var row = roots.getAsJsonObject(base);
            effects.add(row.get("effect").getAsString());
            if (row.has("variants")) {
                for (var v : row.getAsJsonArray("variants")) {
                    String id = v.getAsString();
                    if (roots.has(id) || parents.put(id, base) != null) {
                        throw new AssertionError("duplicate family " + id);
                    }
                }
            }
        }
        var all = new HashSet<>(roots.keySet());
        all.addAll(parents.keySet());
        if (!all.equals(new HashSet<>(ids))) {
            throw new AssertionError("family coverage");
        }
        var pool = input("effects");
        if (pool != null) {
            effects.clear();
            for (var e : pool.getAsJsonArray()) {
                if (!effects.add(e.getAsString())) {
                    throw new AssertionError("duplicate effect");
                }
            }
        }
        return new ExpectedCatalogue(ids, parents, List.copyOf(effects));
    }

    Map<String, String> students() {
        var links = new HashMap<>(parents);
        input("buffs")
                .getAsJsonObject()
                .entrySet()
                .forEach(
                        e -> {
                            var row = e.getValue().getAsJsonObject();
                            if (row.has("student")) {
                                links.put(e.getKey(), row.get("student").getAsString());
                            }
                        });
        return links;
    }

    List<String> family(String id) {
        var parents = students();
        String root = parents.getOrDefault(id, id);
        return ids.stream()
                .filter(x -> !id.equals(x) && root.equals(parents.getOrDefault(x, x)))
                .toList();
    }

    Map<String, List<String>> recipes() {
        return Map.of(
                "sew",
                ids.stream().map(x -> Bapp.ID + ":sew/" + x).toList(),
                "upgrade",
                effects.stream().map(x -> Bapp.ID + ":upgrade/" + x.replace(':', '/')).toList(),
                "charge",
                List.of(Bapp.ID + ":charge/totem"),
                "bond_test",
                List.of(Bapp.ID + ":bond_test/plus", Bapp.ID + ":bond_test/minus"));
    }
}
