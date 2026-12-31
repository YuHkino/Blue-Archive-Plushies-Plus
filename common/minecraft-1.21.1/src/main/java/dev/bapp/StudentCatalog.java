package dev.bapp;

import com.google.gson.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/** Client resource data, independent of player identity, menus and the sound engine. */
public final class StudentCatalog {
    public static final int LIMIT = 30;
    public static final List<String> ACTIONS =
            List.of("chat", "hold", "release", "rescue", "idle", "encounter", "eat", "eat_moving");

    public record Field(String id, String label, String value) {}

    public record Profile(List<Field> fields, List<Field> sections) {
        public static final Profile EMPTY = new Profile(List.of(), List.of());
    }

    public record Line(
            String id, String category, String sound, String title, Map<String, String> captions) {}

    private StudentCatalog() {}

    private static String string(JsonObject row, String key, int max) {
        var value = row.get(key);
        if (value == null
                || !value.isJsonPrimitive()
                || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()
                || value.getAsString().length() > max) {
            throw new IllegalArgumentException("Invalid " + key);
        }
        return value.getAsString();
    }

    private static String key(JsonObject row, String name) {
        String value = string(row, name, 160);
        if (!value.matches("[a-z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid " + name);
        }
        return value;
    }

    public static JsonObject read(InputStream input) throws IOException {
        int limit = 128 * 1024;
        byte[] bytes = input.readNBytes(limit + 1);
        if (bytes.length > limit) {
            throw new IOException("Oversized student manifest");
        }
        var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
        return JsonParser.parseString(text.toString()).getAsJsonObject();
    }

    private static boolean flag(JsonObject row, String name) {
        if (!row.has(name)) {
            return false;
        }
        if (!(row.get(name) instanceof JsonPrimitive value) || !value.isBoolean()) {
            throw new IllegalArgumentException("Expected boolean " + name);
        }
        return value.getAsBoolean();
    }

    private static String sound(JsonElement element) {
        if (element instanceof JsonPrimitive value && value.isString()) {
            var path = value.getAsString();
            if (path.length() <= 192
                    && !path.contains("..")
                    && !("/" + path + "/").contains("/./")
                    && path.matches("[a-z0-9_.-]+(/[a-z0-9_.-]+)*")) {
                return path;
            }
        }
        throw new IllegalArgumentException("Invalid sound");
    }

    public static Map<String, List<String>> pools(JsonObject data) {
        var result = new HashMap<String, List<String>>();
        for (String action : data.keySet()) {
            if (!ACTIONS.contains(action)) {
                throw new IllegalArgumentException("Unknown voice pool " + action);
            }
            var clips = new ArrayList<String>();
            for (var value : data.getAsJsonArray(action)) {
                clips.add(sound(value));
            }
            if (!clips.isEmpty()) {
                result.put(action, List.copyOf(clips));
            }
        }
        return Map.copyOf(result);
    }

    private static boolean extendsBase(JsonObject data) {
        if (!data.has("version") || !"1".equals(data.get("version").toString())) {
            throw new IllegalArgumentException("Unsupported student resource");
        }
        return switch (data.has("mode") ? key(data, "mode") : "replace") {
            case "replace" -> false;
            case "extend" -> true;
            default -> throw new IllegalArgumentException("Unknown inheritance mode");
        };
    }

    private static JsonArray rows(JsonObject data, String name, int max) {
        var values = data.has(name) ? data.getAsJsonArray(name) : new JsonArray();
        if (values.size() > max) {
            throw new IllegalArgumentException("Too many " + name);
        }
        return values;
    }

    private static <T> List<T> merge(
            JsonObject data,
            String name,
            List<T> base,
            Function<T, String> id,
            Function<JsonObject, T> parse,
            int max) {
        var result = new LinkedHashMap<String, T>();
        if (extendsBase(data)) {
            for (var value : base) {
                result.put(id.apply(value), value);
            }
        }
        var seen = new HashSet<String>();
        for (var element : rows(data, name, max)) {
            var row = element.getAsJsonObject();
            var k = key(row, "id");
            if (!seen.add(k)) {
                throw new IllegalArgumentException("Duplicate entry " + k);
            }
            if (flag(row, "remove")) {
                if (result.remove(k) == null) {
                    throw new IllegalArgumentException("Unknown inherited entry " + k);
                }
            } else {
                result.put(k, parse.apply(row));
            }
        }
        if (result.size() > max) {
            throw new IllegalArgumentException("Too many inherited " + name);
        }
        return List.copyOf(result.values());
    }

    public static Profile profile(JsonObject data, Profile base) {
        if (data == null) {
            return base;
        }
        Function<JsonObject, Field> field =
                row -> new Field(key(row, "id"), key(row, "label"), key(row, "value"));
        return new Profile(
                merge(data, "fields", base.fields(), Field::id, field, 16),
                merge(data, "sections", base.sections(), Field::id, field, 12));
    }

    private static Line line(JsonObject row) {
        String sound = sound(row.get("sound"));
        var captions = new HashMap<String, String>();
        if (row.has("captions")) {
            var values = row.getAsJsonObject("captions");
            for (String locale : List.of("zh_cn", "en_us", "ja_jp", "ko_kr")) {
                if (values.has(locale)) {
                    captions.put(locale, string(values, locale, 240));
                }
            }
        }
        return new Line(
                key(row, "id"),
                key(row, "category"),
                sound,
                row.has("title") ? key(row, "title") : "",
                Map.copyOf(captions));
    }

    public static List<Line> library(JsonObject data, List<Line> base) {
        if (data == null) {
            return base;
        }
        flag(data, "syncPools");
        var result = merge(data, "entries", base, Line::id, StudentCatalog::line, LIMIT);
        var sounds = new HashSet<String>();
        for (var line : result) {
            if (!sounds.add(line.sound())) {
                throw new IllegalArgumentException("Repeated sound");
            }
        }
        return result;
    }

    /**
     * Old packs have no stable captions. Balance available pools without changing interaction
     * playback.
     */
    public static List<Line> legacy(Function<String, List<String>> pools) {
        var found = new LinkedHashMap<String, Line>();
        var sources = ACTIONS.stream().map(pools).toList();
        for (int i = 0; i < 256 && found.size() < LIMIT; i++) {
            boolean any = false;
            for (int j = 0; j < ACTIONS.size() && found.size() < LIMIT; j++) {
                if (i >= sources.get(j).size()) {
                    continue;
                }
                any = true;
                String sound = sources.get(j).get(i);
                found.putIfAbsent(sound, new Line(sound, ACTIONS.get(j), sound, "", Map.of()));
            }
            if (!any) {
                break;
            }
        }
        return List.copyOf(found.values());
    }
}
