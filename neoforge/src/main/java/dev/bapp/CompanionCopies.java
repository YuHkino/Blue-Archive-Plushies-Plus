package dev.bapp;

import java.util.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Freeze confirmed simultaneous copies; never turn a storage rollback into two legitimate items. */
final class CompanionCopies {
    private final CompanionLedger ledger;

    CompanionCopies(CompanionLedger ledger) { this.ledger=ledger; }

    // World-local and transient. Re-check the actual other inventory before touching either stack.
    private final Map<Player,Set<UUID>> samples=new WeakHashMap<>();

    Set<UUID> begin(Player player) {
        var seen=new HashSet<UUID>();
        samples.put(player,seen);
        return seen;
    }

    UUID inspect(Player player,ItemStack stack,Set<UUID> seen) {
        if(DollKind.standard(stack)) return null;
        Companions.ensureSerial(player,stack);
        var serial=Companions.id(stack);
        if(serial==null) return null;
        if(!seen.add(serial)) {
            ledger.safety.hold(serial.toString(),"duplicate_inventory");
            return null;
        }
        for(var entry:samples.entrySet()) {
            var other=entry.getKey();
            if(other==null || other==player || other.isRemoved() || !other.isAlive()
                    || !entry.getValue().contains(serial)) continue;
            if(!otherStack(other,stack).isEmpty()) {
                ledger.safety.hold(serial.toString(),"duplicate_carriers");
                return null;
            }
        }
        return serial;
    }

    private static ItemStack otherStack(Player player,ItemStack stack) {
        var inventory=player.getInventory();
        for(int slot=0;slot<inventory.getContainerSize();slot++) {
            var other=inventory.getItem(slot);
            if(other!=stack && other.getItem()==stack.getItem() && other.getCount()==1
                    && Companions.id(stack).equals(Companions.id(other))
                    && Companions.generation(stack)==Companions.generation(other)
                    && Objects.equals(Companions.holder(stack),Companions.holder(other))) return other;
        }
        return ItemStack.EMPTY;
    }
}
