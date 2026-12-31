package dev.bapp;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Server-only identity data. A personal profile, maker name or carrier is never proof of ownership.
 */
final class CompanionRegistry {
    private final CompanionLedger ledger;
    private final CompoundTag entries;

    CompanionRegistry(CompanionLedger ledger, CompoundTag entries) {
        this.ledger = ledger;
        this.entries = entries;
    }

    int size() {
        return entries.size();
    }

    CompoundTag save() {
        return entries.copy();
    }

    private long revision;

    long revision() {
        return revision;
    }

    boolean active(String id) {
        return entries.contains(id);
    }

    boolean matches(ItemStack stack) {
        return compatible(stack) && !ledger.safety.blocked(Companions.id(stack).toString());
    }

    boolean compatible(ItemStack stack) {
        UUID serial = Companions.id(stack);
        if (!(stack.getItem() instanceof PlushItem)
                || DollKind.of(stack) != DollKind.NUMBERED
                || serial == null) {
            return false;
        }
        var entry = entries.getCompound(serial.toString());
        return CompanionIdentity.matches(entry, Companions.holder(stack), Companions.role(stack));
    }

    void assign(ItemStack stack) {
        var entry = CompanionIdentity.entry(Companions.holder(stack), Companions.role(stack));
        revision++;
        entries.put(Companions.id(stack).toString(), entry);
        ledger.setDirty();
    }

    /** Never transfer a serial while a second physical copy is known to be elsewhere. */
    boolean transferable(Player player, ItemStack stack) {
        UUID serial = Companions.id(stack);
        if (serial == null || !matches(stack) || ledger.reserved(serial.toString())) {
            return false;
        }
        var level = (ServerLevel) player.level();
        if (ledger.presence.anchored(level, serial)) {
            return false;
        }
        var inventory = player.getInventory();
        var search = new CompanionSearch(level, serial);
        boolean skipped = false;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var item = inventory.getItem(i);
            if (item == stack && !skipped) {
                skipped = true;
                continue;
            }
            if (!search.find(item).isEmpty()) {
                return false;
            }
        }
        if (!search.find(player.getEnderChestInventory()).isEmpty()
                || CompanionSearch.menu(player, search.probe)) {
            return false;
        }
        if (!StorageAdapters.probe(search.probe, a -> a.entity(player), 0).isEmpty()) {
            return false;
        }
        return !search.probe.incomplete()
                && CompanionSearch.custody(player, serial, true) == StorageProbe.Result.ABSENT;
    }

    String owner(String id) {
        var row = entries.getCompound(id);
        return row.hasUUID("owner") ? row.getUUID("owner").toString() : "";
    }

    boolean owns(Player player, String id) {
        var entry = entries.getCompound(id);
        return entry.hasUUID("owner") && player.getUUID().equals(entry.getUUID("owner"));
    }

    static boolean manages(Player player, UUID serial) {
        if (!(player.level() instanceof ServerLevel level)
                || !player.isAlive()
                || player.isSpectator()
                || !Companions.registered(player, serial)) {
            return false;
        }
        return CompanionLedger.get(level).registry.owns(player, serial.toString());
    }

    void forget(String id) {
        entries.remove(id);
        revision++;
    }
}
