package dev.bapp;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * Preserve unknown components, mismatched block types and malformed tags verbatim, server-side
 * only.
 */
final class StoredPlush {
    private StoredPlush() {}

    static ItemStack decode(HolderLookup.Provider registries, Tag raw, Block block) {
        if (raw instanceof CompoundTag tag) {
            try {
                var result = ItemStack.parseOptional(registries, tag);
                if (result.is(block.asItem()) && result.getCount() == 1) {
                    return result;
                }
            } catch (RuntimeException unavailableCodec) {
                // Retain the original below; a future restart with the missing dependency can
                // retry.
            }
        }
        return ItemStack.EMPTY;
    }

    static UUID serial(Tag raw) {
        if (!(raw instanceof CompoundTag tag)) {
            return null;
        }
        var data = tag.getCompound("components").getCompound("minecraft:custom_data");
        String key = Bapp.ID + ":serial";
        return data.hasUUID(key) ? data.getUUID(key) : null;
    }

    static void archive(ServerLevel level, BlockPos pos, String role, Tag raw) {
        var ledger = CompanionLedger.get(level);
        var row = new CompoundTag();
        row.putString("role", role);
        row.putString("world", level.dimension().location().toString());
        row.putLong("pos", pos.asLong());
        row.put("raw", raw.copy());
        var serial = serial(raw);
        if (serial != null) {
            ledger.safety.hold(serial.toString(), "unreadable_block");
        }
        ledger.quarantine.put(UUID.randomUUID().toString(), row);
        ledger.setDirty();
    }
}
