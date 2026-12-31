package dev.bapp.client;

import com.google.gson.*;
import dev.bapp.*;
import dev.bapp.StudentCatalog.*;
import java.io.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Main-thread cache. An absent manifest inherits; an explicit empty replacement stays empty. */
final class StudentResources {
    private static final Map<String, Profile> profiles = new HashMap<>();
    private static final Map<String, Optional<List<Line>>> libraries = new HashMap<>();
    private static ResourceManager resources;
    static int revision;

    private StudentResources() {}

    static void reload(ResourceManager manager) {
        resources = manager;
        profiles.clear();
        libraries.clear();
        revision++;
    }

    private static <T> T read(String file, Function<JsonObject, T> decoder, T fallback) {
        if (resources == null) {
            return fallback;
        }
        try {
            var resource =
                    resources.getResource(
                            ResourceLocation.fromNamespaceAndPath(Bapp.ID, file + ".json"));
            if (resource.isEmpty()) {
                return fallback;
            }
            try (var stream = resource.get().open()) {
                return decoder.apply(StudentCatalog.read(stream));
            }
        } catch (IOException | RuntimeException invalid) {
            com.mojang.logging.LogUtils.getLogger()
                    .warn("Ignored invalid student resource {}", file, invalid);
            return fallback;
        }
    }

    static Profile profile(String id, String base) {
        var parent = base.equals(id) ? Profile.EMPTY : profile(base, base);
        return profiles.computeIfAbsent(
                id,
                k -> read("profiles/" + k, data -> StudentCatalog.profile(data, parent), parent));
    }

    private static Optional<List<Line>> explicit(String id, String base) {
        var parent = base.equals(id) ? Optional.<List<Line>>empty() : explicit(base, base);
        return libraries.computeIfAbsent(
                id,
                k ->
                        read(
                                "voice_library/" + k,
                                data ->
                                        Optional.of(
                                                StudentCatalog.library(
                                                        data, parent.orElse(List.of()))),
                                parent));
    }

    static List<Line> lines(String id, String base, boolean collected) {
        if (!collected) {
            return List.of();
        }
        return explicit(id, base)
                .orElseGet(() -> StudentCatalog.legacy(action -> Feedback.clips(id, action)));
    }
}
