package dev.bapp;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

/** Allow respawn inventory/grave handlers to settle before any death parcel is delivered. */
final class DeathGuard {
    private final Map<String, Long> retry = new HashMap<>();

    static void mark(CompoundTag entry, ItemEntity drop) {
        entry.putString("deathWorld", drop.level().dimension().location().toString());
        entry.putLong("deathPos", drop.blockPosition().asLong());
    }

    boolean waiting(Player player, String id, CompoundTag entry, CompanionLedger ledger) {
        if (!entry.contains("deathWorld") || !(player instanceof ServerPlayer server)) {
            return false;
        }
        long now = server.serverLevel().getGameTime();
        if (now < retry.computeIfAbsent(id, k -> now + 60)) {
            return true;
        }
        retry.put(id, now + 100);
        var pos = BlockPos.of(entry.getLong("deathPos"));
        for (var level : server.getServer().getAllLevels()) {
            if (!level.dimension().location().toString().equals(entry.getString("deathWorld"))) {
                continue;
            }
            if (!level.hasChunkAt(pos) || !level.areEntitiesLoaded(ChunkPos.asLong(pos))) {
                return true;
            }
            var search = new CompanionSearch(level, UUID.fromString(id));
            var active = CompanionSearch.custody(player, UUID.fromString(id), false);
            if (search.near(pos, 4) || active == StorageProbe.Result.FOUND) {
                ledger.safety.hold(id, "death_custody");
                return true;
            }
            if (search.probe.incomplete() || active == StorageProbe.Result.UNKNOWN) {
                return true;
            }
            retry.remove(id);
            return false;
        }
        return true;
    }
}
