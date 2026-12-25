package dev.bapp;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.nbt.*;

/** One last intent per serial. Force the new file before replacing the previous one. */
final class JournalStore {
    private final Path directory;

    JournalStore(Path directory) { this.directory=directory; }

    private Path file(String id) { return directory.resolve(UUID.fromString(id)+".nbt"); }

    void write(String id,CompoundTag intent) throws IOException {
        Files.createDirectories(directory);
        Path target=file(id);
        Path temporary=target.resolveSibling(target.getFileName()+".tmp");
        NbtIo.writeCompressed(intent,temporary);
        try(var channel=FileChannel.open(temporary,StandardOpenOption.WRITE)) { channel.force(true); }
        // Do not silently fall back to an in-place write on unsupported file systems.
        Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }

    CompoundTag read(String id) throws IOException {
        return NbtIo.readCompressed(file(id),NbtAccounter.create(4L*1024*1024));
    }

    void check(BiConsumer<String,String> verify) throws IOException {
        if(!Files.exists(directory)) return;
        try(var files=Files.newDirectoryStream(directory,"*.nbt")) {
            for(Path path:files) {
                String name=path.getFileName().toString();
                String id=name.substring(0,name.length()-4);
                try {
                    if(!UUID.fromString(id).toString().equals(id)) continue;
                } catch(IllegalArgumentException other) { continue; }
                String token="";
                try {
                    var entry=read(id);
                    if(id.equals(entry.getString("id"))) token=entry.getString("token");
                } catch(IOException | RuntimeException corrupt) {
                    // Quarantine just this serial, never discard an unreadable record.
                }
                verify.accept(id,token);
            }
        }
    }
}
