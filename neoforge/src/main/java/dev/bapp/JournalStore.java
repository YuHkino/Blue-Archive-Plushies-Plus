package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;
import static dev.bapp.JournalFiles.*;

/** Durable per-serial intent; never overwrite a conflicting single, damaged pack or lost index. */
final class JournalStore {
    private final Path directory;
    private final JournalIndex index=new JournalIndex();
    private final Fault fault;
    private final int targetSize;

    JournalStore(Path directory) { this(directory,NORMAL,2*1024*1024); }
    JournalStore(Path directory,Fault fault,int targetSize) {
        this.directory=directory;
        this.fault=fault;
        this.targetSize=targetSize;
    }
    int singles() { return index.singles.size(); }
    int packs() { return index.packs.size(); }
    int damaged() { return index.damaged.size(); }
    int conflicts() { return index.conflicts.size(); }
    boolean blocked(String id) { return index.blocked(id); }
    boolean interrupted(String id) { return index.singles.contains(id) && index.locations.containsKey(id) && !blocked(id); }
    List<String> legacyIds() { return List.copyOf(index.singles); }
    private Path file(String id) { return directory.resolve(UUID.fromString(id)+".nbt"); }
    private Path packPath(int shard) { return directory.resolve("pack-"+shard+".nbt"); }

    private CompoundTag load(int number) throws IOException {
        try {
            var rows=bucket(packPath(number),number);
            if(rows.isEmpty() && index.packs.contains(number)) throw new IOException("Missing pack "+number);
            return rows;
        } catch(IOException | RuntimeException bad) {
            index.damaged.add(number);
            throw bad;
        }
    }

    private Prepared prepareBucket(String id,CompoundTag intent) throws IOException {
        if(intent.sizeInBytes()>6*1024*1024) throw new IOException("Oversized custody intent "+id);
        int number=index.locations.getOrDefault(id,shard(id));
        var rows=load(number);
        if(index.locations.containsKey(id) && !rows.contains(id)) throw new IOException("Lost entry "+id);
        // Only new entries spill. Existing entries never move between two independently committed files.
        if(!rows.contains(id) && rows.sizeInBytes()+intent.sizeInBytes()>targetSize) {
            number=overflow(id);
            rows=load(number);
            if(rows.contains(id)) throw new IOException("Unindexed secondary entry "+id);
        }
        rows.put(id,intent);
        int destination=number;
        var staged=preparePack(packPath(number),rows,fault);
        return ()->{
            staged.publish();
            index.packs.add(destination);
            index.locations.put(id,destination);
        };
    }

    void write(String id,CompoundTag intent) throws IOException {
        prepare(id,intent).publish();
    }

    Prepared prepare(String id,CompoundTag intent) throws IOException {
        if(!canonical(id) || blocked(id) || !id.equals(intent.getString("id")) || !canonical(intent.getString("token")))
            throw new IOException("Invalid or quarantined intent "+id);
        if(index.singles.contains(id) || Files.exists(file(id))) {
            if(index.locations.containsKey(id)) throw new IOException("Finish interrupted compaction first: "+id);
            if(!Files.exists(file(id))) throw new IOException("Missing journal "+id);
            var staged=JournalFiles.prepare(file(id),intent,fault);
            return ()->{
                staged.publish();
                index.singles.add(id);
            };
        }
        return prepareBucket(id,intent);
    }

    CompoundTag read(String id) throws IOException {
        if(blocked(id)) throw new IOException("Ambiguous journal "+id);
        if(index.singles.contains(id)) return JournalFiles.read(file(id));
        return load(index.locations.getOrDefault(id,shard(id))).getCompound(id);
    }

    void check(BiConsumer<String,String> verify) throws IOException { index.scan(directory,verify); }

    boolean compact(String id,String expected) throws IOException {
        if(blocked(id) || !index.singles.contains(id) || !canonical(expected)) return false;
        var source=file(id);
        var original=JournalFiles.read(source);
        if(!id.equals(original.getString("id")) || !expected.equals(original.getString("token"))) return false;
        if(!index.locations.containsKey(id)) prepareBucket(id,original).publish();
        fault.check("after_publish");
        if(!original.equals(load(index.locations.get(id)).get(id)) || !original.equals(JournalFiles.read(source)))
            throw new IOException("Changed journal "+id);
        fault.check("before_retire");
        Files.delete(source);
        index.singles.remove(id);
        return true;
    }
}
