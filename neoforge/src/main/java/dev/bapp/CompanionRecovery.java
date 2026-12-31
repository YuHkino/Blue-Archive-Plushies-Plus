package dev.bapp;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Only transfer existing parcels. A sighting or a journal token never authorizes creation. */
final class CompanionRecovery {
    private CompanionRecovery() {}

    static boolean clear(CompanionLedger ledger, Player player, String id, CompoundTag parcel) {
        return SourceWitness.clear(player, id, parcel, ledger)
                && !ledger.presence.anchored((ServerLevel) player.level(), UUID.fromString(id))
                && !CompanionSearch.carried(player, id);
    }

    static ItemStack checked(CompanionLedger ledger, Player player, String id, CompoundTag row) {
        var stack = ItemStack.parseOptional(player.registryAccess(), row.getCompound("parcel"));
        if (!ledger.registry.matches(stack)
                || !id.equals(ServiceDesk.key(stack))
                || !Companions.role(stack).equals(row.getString("role"))) {
            return ItemStack.EMPTY;
        }
        var holder = Companions.holder(stack);
        if (holder != null && !holder.toString().equals(row.getString("owner"))) {
            return ItemStack.EMPTY;
        }
        return stack;
    }
}
