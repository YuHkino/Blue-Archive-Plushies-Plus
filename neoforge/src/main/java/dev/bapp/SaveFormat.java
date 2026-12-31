package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Check before SavedData can treat an unreadable file as an empty world. Never downgrade on error.
 */
final class SaveFormat {
    private static final int CURRENT = 3;

    private SaveFormat() {}

    private static String writer() {
        return ModList.get()
                .getModContainerById(Bapp.ID)
                .orElseThrow()
                .getModInfo()
                .getVersion()
                .toString();
    }

    static void preflight(ServerAboutToStartEvent event) {
        var path =
                event.getServer()
                        .getWorldPath(LevelResource.ROOT)
                        .resolve("data")
                        .resolve(Bapp.ID + "_companions.dat");
        if (!Files.notExists(path.resolveSibling(CompanionIdentity.FABRIC_FILE + ".dat"))
                || !Files.notExists(path.resolveSibling(CompanionIdentity.FABRIC_FILE + ".id"))) {
            throw new IllegalStateException(
                    "Fabric companion world detected. Restore a matching NeoForge backup.");
        }
        if (Files.notExists(path)) {
            requireFresh(path);
            return;
        }
        try {
            var file = NbtIo.readCompressed(path, NbtAccounter.create(512L * 1024 * 1024));
            if (!file.contains("data", Tag.TAG_COMPOUND)) {
                throw new IOException("Missing SavedData");
            }
            var root = file.getCompound("data");
            check(root);
            com.mojang.logging.LogUtils.getLogger()
                    .info(
                            "BAPP ledger schema={} writer={} reader={}",
                            CURRENT,
                            root.getString("last_writer"),
                            writer());
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException(
                    "BAPP: incompatible companion data. Restore matching mod and complete backup: "
                            + path,
                    ex);
        }
    }

    static CompanionLedger fresh(MinecraftServer server) {
        var path =
                server.getWorldPath(LevelResource.ROOT)
                        .resolve("data")
                        .resolve(Bapp.ID + "_companions.dat");
        requireFresh(path);
        return new CompanionLedger();
    }

    static void requireFresh(Path path) {
        var dir = path.resolveSibling(Bapp.ID + "_journal");
        if (Files.notExists(path) && Files.notExists(dir)) {
            return;
        }
        if (Files.notExists(path)) {
            try (var files = Files.newDirectoryStream(dir)) {
                if (!files.iterator().hasNext()) {
                    return;
                }
            } catch (IOException error) {
                throw new IllegalStateException("Cannot inspect BAPP journal", error);
            }
        }
        throw new IllegalStateException(
                "Refusing an empty replacement ledger. Restore the complete BAPP world: " + path);
    }

    // Future readers dispatch supported schemas here before validating current fields.
    static void check(CompoundTag root) {
        if (!root.contains("storage_schema", Tag.TAG_INT)
                || !root.contains("minimum_reader", Tag.TAG_INT)
                || root.getInt("storage_schema") != CURRENT
                || root.getInt("minimum_reader") != CURRENT
                || root.getString("last_writer").isBlank()
                || !"complete".equals(root.getString("migration_state"))
                || !root.contains("roles", Tag.TAG_COMPOUND)) {
            throw new IllegalStateException("Unsupported or incomplete BAPP migration");
        }
        if (root.getCompound("roles").isEmpty()) {
            throw new IllegalStateException("Empty BAPP catalogue history");
        }
        RoleLifecycle.validateHistory(root.getCompound("roles"));
        var pending = root.getCompound("pending");
        for (String key : pending.getAllKeys()) {
            if (!JournalFiles.canonical(key)
                    || !(pending.get(key) instanceof ListTag list)
                    || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) {
                throw new IllegalStateException("Unreadable BAPP return queue: " + key);
            }
            for (int i = 0; i < list.size(); i++) {
                if (!list.getCompound(i).contains("item", Tag.TAG_COMPOUND)) {
                    throw new IllegalStateException("Missing BAPP return item: " + key);
                }
            }
        }
        for (String name :
                new String[] {
                    "holds",
                    "receipts",
                    "identities",
                    "anchors",
                    "totals",
                    "desk",
                    "pending",
                    "quarantine"
                }) {
            if (!root.contains(name, Tag.TAG_COMPOUND)) {
                throw new IllegalStateException("Invalid ledger field " + name);
            }
            if (name.equals("pending")) {
                continue;
            }
            int type =
                    switch (name) {
                        case "holds" -> Tag.TAG_STRING;
                        default -> Tag.TAG_COMPOUND;
                    };
            var entries = root.getCompound(name);
            for (String key : entries.getAllKeys()) {
                if (!entries.contains(key, type)) {
                    throw new IllegalStateException("Invalid ledger value " + name + "/" + key);
                }
                if (name.equals("identities")) {
                    var entry = entries.getCompound(key);
                    if (!JournalFiles.canonical(key)
                            || !entry.hasUUID("owner")
                            || !root.getCompound("roles")
                                    .contains(entry.getString("role"), Tag.TAG_COMPOUND)) {
                        throw new IllegalStateException("Invalid BAPP identity " + key);
                    }
                }
            }
        }
    }

    static void stamp(CompoundTag root) {
        root.putInt("storage_schema", CURRENT);
        root.putInt("minimum_reader", CURRENT);
        root.putString("migration_state", "complete");
        root.putString("last_writer", writer());
        root.put("roles", RoleLifecycle.history());
    }
}
