package dev.bapp;

import com.google.gson.*;
import com.google.gson.stream.*;
import dev.bapp.core.MotionClip;
import dev.bapp.core.MusicWheel;
import java.io.IOException;
import java.io.Reader;
import java.util.*;
import java.util.ArrayList;

/** Versioned linear motion export, shared by validation and the classpath catalogue. */
public record MotionDraft(int version, MusicWheel.Action action) {
    public MotionDraft {
        if (version != 1 || action == null || action.clip() == null) {
            throw new IllegalArgumentException("Expected a version 1 motion");
        }
    }

    public static MusicWheel.Action read(Reader input, Map<String, Integer> modelSizes) {
        return read(parse(input), modelSizes);
    }

    static JsonObject parse(Reader source) {
        try (var in = new JsonReader(source)) {
            var value = element(in, 0);
            require(in.peek() == JsonToken.END_DOCUMENT, "Trailing JSON content");
            return value.getAsJsonObject();
        } catch (IOException | IllegalStateException e) {
            throw new IllegalArgumentException("Invalid motion JSON", e);
        }
    }

    private static JsonElement element(JsonReader in, int depth) throws IOException {
        require(depth <= 64, "Motion JSON nesting exceeds 64");
        return switch (in.peek()) {
            case BEGIN_OBJECT -> {
                in.beginObject();
                var object = new JsonObject();
                while (in.hasNext()) {
                    String key = in.nextName();
                    require(!object.has(key), "Duplicate JSON key: " + key);
                    object.add(key, element(in, depth + 1));
                }
                in.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                in.beginArray();
                var array = new JsonArray();
                while (in.hasNext()) {
                    array.add(element(in, depth + 1));
                }
                in.endArray();
                yield array;
            }
            case STRING -> new JsonPrimitive(in.nextString());
            case NUMBER -> JsonParser.parseString(in.nextString());
            case BOOLEAN -> new JsonPrimitive(in.nextBoolean());
            case NULL -> {
                in.nextNull();
                yield JsonNull.INSTANCE;
            }
            default -> throw new IllegalArgumentException("Invalid motion JSON token");
        };
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }

    static int integer(JsonElement value) {
        require(
                value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isNumber()
                        && value.toString().matches("-?(0|[1-9][0-9]*)"),
                "Expected integer");
        return Integer.parseInt(value.toString());
    }

    private static String string(JsonElement value) {
        require(
                value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(),
                "Expected string");
        return value.getAsString();
    }

    private static double number(JsonElement value) {
        require(
                value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(),
                "Expected number");
        double result = value.getAsDouble();
        require(Double.isFinite(result), "Expected finite number");
        return result;
    }

    private static void vector(JsonObject value) {
        require(value.keySet().equals(Set.of("x", "y", "z")), "Expected x/y/z vector");
        for (String axis : List.of("x", "y", "z")) {
            require(Math.abs(number(value.get(axis))) <= 4096, "Vector too large");
        }
    }

    private static void track(JsonObject value) {
        vector(value.getAsJsonObject("pivot"));
        for (String channel : List.of("position", "rotation", "scale")) {
            for (var frame : value.getAsJsonArray(channel)) {
                var key = frame.getAsJsonObject();
                number(key.get("time"));
                vector(key.getAsJsonObject("value"));
            }
        }
    }

    static int capacity(JsonObject index) {
        require(integer(index.get("version")) == 1, "Invalid motion catalogue version");
        int capacity =
                index.has("capacity")
                        ? integer(index.get("capacity"))
                        : MusicWheel.DEFAULT_CAPACITY;
        require(capacity >= 2 && capacity <= 12, "Invalid motion capacity");
        var names = new HashSet<String>();
        for (var file : index.getAsJsonArray("files")) {
            String name = string(file);
            require(
                    name.matches("[a-z0-9_-]{1,128}")
                            && !name.equals(MusicWheel.DEFAULT)
                            && names.add(name)
                            && names.size() <= 256,
                    "Invalid motion file list");
        }
        return capacity;
    }

    static MusicWheel.Action read(JsonObject document, Map<String, Integer> modelSizes) {
        MotionDraft draft;
        try {
            require(integer(document.get("version")) == 1, "Invalid motion version");
            var action = document.getAsJsonObject("action");
            string(action.get("id"));
            if (action.has("playback")) {
                require(
                        Set.of("ONCE", "MUSIC_LOOP").contains(string(action.get("playback"))),
                        "Invalid playback");
            }
            var targets = new HashSet<String>();
            for (var target : action.getAsJsonArray("targets")) {
                require(targets.add(string(target)), "Duplicate motion target");
            }
            var clip = action.getAsJsonObject("clip");
            number(clip.get("seconds"));
            track(clip.getAsJsonObject("root"));
            for (var part : clip.getAsJsonArray("parts")) {
                var p = part.getAsJsonObject();
                integer(p.get("first"));
                integer(p.get("end"));
                track(p.getAsJsonObject("track"));
            }
            draft = new Gson().fromJson(document, MotionDraft.class);
        } catch (RuntimeException e) {
            // Gson wraps record constructor failures, including unsupported versions.
            throw new IllegalArgumentException("Invalid motion draft", e);
        }
        if (draft == null) {
            throw new IllegalArgumentException("Empty motion");
        }
        var action = draft.action;
        var clip = action.clip();
        if (clip.seconds() > 120 || clip.parts().size() > 1024) {
            throw new IllegalArgumentException("Motion limits exceeded");
        }
        var tracks = new ArrayList<MotionClip.Track>();
        tracks.add(clip.root());
        clip.parts().forEach(p -> tracks.add(p.track()));
        int keys = 0;
        for (var track : tracks) {
            for (var channel :
                    java.util.List.of(track.position(), track.rotation(), track.scale())) {
                keys += channel.size();
                for (var key : channel) {
                    var v = key.value();
                    if (Math.max(Math.abs(v.x()), Math.max(Math.abs(v.y()), Math.abs(v.z())))
                            > 4096) {
                        throw new IllegalArgumentException("Motion vector too large");
                    }
                }
            }
        }
        if (keys > 10000) {
            throw new IllegalArgumentException("Too many motion keys");
        }
        for (String target : action.targets()) {
            if (target.equals("*")) {
                continue;
            }
            Integer size = modelSizes.get(target);
            if (size == null || action.clip().parts().stream().anyMatch(p -> p.end() > size)) {
                throw new IllegalArgumentException("Incompatible target: " + target);
            }
        }
        return action;
    }
}
