package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Check before SavedData can treat an unreadable file as an empty world. Never downgrade on error. */
final class SaveFormat {
    private static final int CURRENT=2;
    private SaveFormat() {}

    static void preflight(ServerAboutToStartEvent event) {
        var path=event.getServer().getWorldPath(LevelResource.ROOT).resolve("data")
                .resolve(Bapp.ID+"_companions.dat");
        if(Files.notExists(path)) {
            requireFresh(path);
            return;
        }
        try {
            var file=NbtIo.readCompressed(path,NbtAccounter.create(512L*1024*1024));
            if(!file.contains("data",Tag.TAG_COMPOUND)) throw new IOException("Missing SavedData");
            check(file.getCompound("data"));
        } catch(IOException | RuntimeException ex) {
            throw new IllegalStateException("BAPP: incompatible companion data. Restore matching mod and complete backup: "+path,ex);
        }
    }

    static CompanionLedger fresh(net.minecraft.server.MinecraftServer server) {
        var path=server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(Bapp.ID+"_companions.dat");
        requireFresh(path);
        return new CompanionLedger();
    }

    static void requireFresh(Path path) {
        var dir=path.resolveSibling(Bapp.ID+"_journal");
        if(Files.notExists(path) && Files.notExists(dir)) return;
        if(Files.notExists(path)) try(var files=Files.newDirectoryStream(dir)) {
            if(!files.iterator().hasNext()) return;
        } catch(IOException error) {
            throw new IllegalStateException("Cannot inspect BAPP journal",error);
        }
        throw new IllegalStateException("Refusing an empty replacement ledger. Restore the complete BAPP world: "+path);
    }

    static void check(CompoundTag root) {
        if(root.contains("storage_schema") || root.contains("minimum_reader") || root.contains("roles")
                || root.contains("migration_state") || root.contains("last_writer")) {
            if(root.getInt("storage_schema")!=CURRENT || root.getInt("minimum_reader")!=CURRENT
                    || !"complete".equals(root.getString("migration_state"))
                    || !root.contains("roles",Tag.TAG_COMPOUND))
                throw new IllegalStateException("Unsupported or incomplete BAPP migration");
            if(root.getCompound("roles").isEmpty()) throw new IllegalStateException("Empty BAPP catalogue history");
            RoleLifecycle.validateHistory(root.getCompound("roles"));
        }
        var pending=root.getCompound("pending");
        for(String key:pending.getAllKeys()) {
            if(!(pending.get(key) instanceof ListTag list)
                    || !list.isEmpty() && list.getElementType()!=Tag.TAG_COMPOUND)
                throw new IllegalStateException("Unreadable BAPP return queue: "+key);
            for(int i=0;i<list.size();i++) if(!list.getCompound(i).contains("item",Tag.TAG_COMPOUND))
                throw new IllegalStateException("Missing BAPP return item: "+key);
        }
        for(String name:new String[]{"holds","receipts","identities","offline","anchors","totals","desk",
                "partialOffline","pending","retired","generations","quarantine"}) {
            if(root.contains(name) && !root.contains(name,Tag.TAG_COMPOUND))
                throw new IllegalStateException("Invalid ledger field "+name);
        }
    }

    static void stamp(CompoundTag root) {
        root.putInt("storage_schema",CURRENT);
        root.putInt("minimum_reader",CURRENT);
        root.putString("migration_state","complete");
        root.putString("last_writer","0.4.0-beta.1");
        root.put("roles",RoleLifecycle.history());
    }
}
