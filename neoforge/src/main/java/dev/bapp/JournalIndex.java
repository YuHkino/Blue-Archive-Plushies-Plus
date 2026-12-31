package dev.bapp;

import static dev.bapp.JournalFiles.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;

/**
 * Only the journal worker may change its reserved shard. Server-side readers see concurrent
 * indexes.
 */
final class JournalIndex {
    final Set<Integer> damaged = ConcurrentHashMap.newKeySet();
    final Set<Integer> packs = ConcurrentHashMap.newKeySet();
    final Map<String, Integer> locations = new ConcurrentHashMap<>();
    final Set<String> conflicts = ConcurrentHashMap.newKeySet();

    boolean blocked(String id) {
        if (conflicts.contains(id)) {
            return true;
        }
        return !damaged.isEmpty()
                && (!canonical(id)
                        || damaged.contains(shard(id))
                        || damaged.contains(overflow(id)));
    }

    void scan(Path directory, BiConsumer<String, String> verify) throws IOException {
        packs.clear();
        conflicts.clear();
        locations.clear();
        damaged.clear();
        if (Files.notExists(directory)) {
            return;
        }
        try (var files = Files.newDirectoryStream(directory, "*.nbt")) {
            for (Path path : files) {
                String name = path.getFileName().toString();
                String id = name.substring(0, name.length() - 4);
                if (!id.startsWith("pack-")) {
                    throw new IOException("Unexpected journal file " + path);
                }
                {
                    int number = Integer.parseInt(id.substring(5));
                    if (number < 0
                            || number >= SHARDS + 65536
                            || !name.equals("pack-" + number + ".nbt")) {
                        throw new IOException("Unknown journal layout " + path);
                    }
                    CompoundTag entries;
                    try {
                        entries = bucket(path, number);
                    } catch (IOException | RuntimeException bad) {
                        damaged.add(number);
                        com.mojang.logging.LogUtils.getLogger()
                                .error("BAPP isolated unreadable pack {}", number, bad);
                        continue;
                    }
                    packs.add(number);
                    for (String key : entries.getAllKeys()) {
                        if (locations.putIfAbsent(key, number) != null) {
                            conflicts.add(key);
                        }
                        verify.accept(key, entries.getCompound(key).getString("token"));
                    }
                }
            }
        }
        for (String id : conflicts) {
            verify.accept(id, "");
        }
    }
}
