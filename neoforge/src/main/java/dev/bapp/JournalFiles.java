package dev.bapp;

import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.nbt.*;

/**
 * Journal files never contain paths supplied by players. Only canonical UUIDs and bounded shard
 * IDs.
 */
final class JournalFiles {
    private JournalFiles() {}

    static final int SHARDS = 1024;

    static int shard(String id) {
        return UUID.fromString(id).hashCode() & (SHARDS - 1);
    }

    static int overflow(String id) {
        return SHARDS + (UUID.fromString(id).hashCode() & 65535);
    }

    static boolean belongs(String id, int number) {
        return (number < SHARDS ? shard(id) : overflow(id)) == number;
    }

    static boolean canonical(String id) {
        try {
            return UUID.fromString(id).toString().equals(id);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static CompoundTag read(Path path) throws IOException {
        return NbtIo.readCompressed(path, NbtAccounter.create(16L * 1024 * 1024));
    }

    static CompoundTag bucket(Path path, int number) throws IOException {
        if (Files.notExists(path)) {
            return new CompoundTag();
        }
        var data = read(path);
        if (data.getInt("format") != 1 || !data.contains("entries", Tag.TAG_COMPOUND)) {
            throw new IOException("Unsupported journal format " + path);
        }
        var rows = data.getCompound("entries");
        if (rows.isEmpty()) {
            throw new IOException("Empty journal shard " + path);
        }
        for (String id : rows.getAllKeys()) {
            var row = rows.getCompound(id);
            if (!canonical(id)
                    || !belongs(id, number)
                    || !id.equals(row.getString("id"))
                    || !canonical(row.getString("token"))) {
                throw new IOException("Malformed custody shard " + path);
            }
        }
        return rows;
    }

    @FunctionalInterface
    interface Fault {
        void check(String phase) throws IOException;
    }

    static final Fault NORMAL = phase -> {};

    static Prepared preparePack(Path target, CompoundTag entries, Fault fault) throws IOException {
        var payload = new CompoundTag();
        payload.putInt("format", 1);
        payload.put("entries", entries);
        return prepare(target, payload, fault);
    }

    static void write(Path target, CompoundTag payload) throws IOException {
        write(target, payload, NORMAL);
    }

    static void write(Path target, CompoundTag payload, Fault fault) throws IOException {
        prepare(target, payload, fault).publish();
    }

    @FunctionalInterface
    interface Prepared {
        void publish() throws IOException;
    }

    static Prepared prepare(Path target, CompoundTag payload, Fault fault) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        fault.check("before_write");
        // The path overload uses SYNC for every buffered write. Finish gzip first, then force
        // exactly once on the same channel. NbtIo closes the stream it is given.
        try (var file = new FileOutputStream(tmp.toFile())) {
            var stream =
                    new BufferedOutputStream(file) {
                        @Override
                        public void close() throws IOException {
                            flush();
                        }
                    };
            NbtIo.writeCompressed(payload, stream);
            stream.flush();
            fault.check("before_force");
            file.getChannel().force(true);
        }
        // Check the exact bytes against the reader's budget before replacing any live data.
        if (!payload.equals(read(tmp))) {
            throw new IOException("Journal verification failed " + target);
        }
        return () -> {
            fault.check("before_replace");
            Files.move(
                    tmp,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        };
    }
}
