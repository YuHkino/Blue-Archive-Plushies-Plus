package dev.bapp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

/** A saved chunk can still contain a removed entity after an independent rollback. */
final class SourceWitness {
    private SourceWitness() {}

    static void mark(CompoundTag parcel, ItemEntity source) {
        parcel.putUUID("sourceDrop", source.getUUID());
        parcel.putLong("sourcePos", source.blockPosition().asLong());
        parcel.putString("sourceWorld", source.level().dimension().location().toString());
    }

    static boolean clear(Player player, String id, CompoundTag parcel, CompanionLedger ledger) {
        if (!parcel.contains("sourceDrop")) {
            return true;
        } // pre-witness parcel or direct gift
        if (!parcel.hasUUID("sourceDrop")) {
            return false;
        }
        for (var world : player.getServer().getAllLevels()) {
            var entity = world.getEntity(parcel.getUUID("sourceDrop"));
            if (entity != null && !entity.isRemoved()) {
                ledger.safety.hold(id, "returned_source");
                return false;
            }
        }
        return true;
    }
}
