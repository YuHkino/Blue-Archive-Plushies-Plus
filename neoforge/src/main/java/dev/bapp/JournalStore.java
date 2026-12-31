package dev.bapp;

import static dev.bapp.JournalFiles.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;

/** Durable per-serial intent; never overwrite a damaged pack or lost index. */
final class JournalStore {
    private final Path directory;
    private final JournalIndex index = new JournalIndex();
    private final Fault fault;
    private final int targetSize;

    JournalStore(Path directory) {
        this(directory, NORMAL, 2 * 1024 * 1024);
    }

    JournalStore(Path directory, Fault fault, int targetSize) {
        this.directory = directory;
        this.fault = fault;
        this.targetSize = targetSize;
    }

    int packs() {
        return index.packs.size();
    }

    int damaged() {
        return index.damaged.size();
    }

    int conflicts() {
        return index.conflicts.size();
    }

    boolean blocked(String id) {
        return index.blocked(id);
    }

    private Path packPath(int shard) {
        return directory.resolve("pack-" + shard + ".nbt");
    }

    private CompoundTag load(int number) throws IOException {
        try {
            var rows = bucket(packPath(number), number);
            if (rows.isEmpty() && index.packs.contains(number)) {
                throw new IOException("Missing pack " + number);
            }
            return rows;
        } catch (IOException | RuntimeException bad) {
            index.damaged.add(number);
            throw bad;
        }
    }

    private Prepared prepareBucket(String id, CompoundTag intent) throws IOException {
        if (intent.sizeInBytes() > 6 * 1024 * 1024) {
            throw new IOException("Oversized custody intent " + id);
        }
        int number = index.locations.getOrDefault(id, shard(id));
        var rows = load(number);
        if (index.locations.containsKey(id) && !rows.contains(id)) {
            throw new IOException("Lost entry " + id);
        }
        // Only new entries spill. Existing entries never move between two independently committed
        // files.
        if (!rows.contains(id) && rows.sizeInBytes() + intent.sizeInBytes() > targetSize) {
            number = overflow(id);
            rows = load(number);
            if (rows.contains(id)) {
                throw new IOException("Unindexed secondary entry " + id);
            }
        }
        rows.put(id, intent);
        int destination = number;
        var staged = preparePack(packPath(number), rows, fault);
        return () -> {
            staged.publish();
            index.packs.add(destination);
            index.locations.put(id, destination);
        };
    }

    void write(String id, CompoundTag intent) throws IOException {
        prepare(id, intent).publish();
    }

    Prepared prepare(String id, CompoundTag intent) throws IOException {
        if (!canonical(id)
                || blocked(id)
                || !id.equals(intent.getString("id"))
                || !canonical(intent.getString("token"))) {
            throw new IOException("Invalid or quarantined intent " + id);
        }
        return prepareBucket(id, intent);
    }

    CompoundTag read(String id) throws IOException {
        if (blocked(id)) {
            throw new IOException("Ambiguous journal " + id);
        }
        return load(index.locations.getOrDefault(id, shard(id))).getCompound(id);
    }

    void check(BiConsumer<String, String> verify) throws IOException {
        index.scan(directory, verify);
    }
}
