package dev.bapp;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Server-only identity data. A personal profile, maker name or carrier is never proof of ownership. */
final class CompanionRegistry {
    private final CompanionLedger ledger;
    private final CompoundTag entries;

    CompanionRegistry(CompanionLedger ledger,CompoundTag entries) {
        this.ledger=ledger;
        this.entries=entries;
    }

    CompoundTag save() { return entries.copy(); }

    boolean live(ItemStack stack) {
        if(!(stack.getItem() instanceof PlushItem) || stack.getCount()!=1) return false;
        UUID serial=Companions.id(stack);
        if(serial==null) return Companions.generation(stack)==0;
        String id=serial.toString();
        return !ledger.safety.blocked(id) && !ledger.retired(id) && ledger.generation(id)==Companions.generation(stack);
    }

    /** Conflicting owner/role is not evidence of destruction. Block operations, don't delete the stack. */
    boolean matches(ItemStack stack) {
        return live(stack) && compatible(stack);
    }

    boolean compatible(ItemStack stack) {
        UUID serial=Companions.id(stack);
        if(serial==null || !entries.contains(serial.toString())) return true;
        var entry=entries.getCompound(serial.toString());
        return entry.hasUUID("owner") && entry.getUUID("owner").equals(Companions.holder(stack))
                && entry.getString("role").equals(Companions.role(stack));
    }

    /** Migrate pre-index saves only from an actual item, not from a client packet or history. */
    void observe(ItemStack stack) {
        UUID serial=Companions.id(stack);
        if(serial!=null && Companions.holder(stack)!=null && !entries.contains(serial.toString()) && live(stack))
            assign(stack);
    }

    void assign(ItemStack stack) {
        var entry=new CompoundTag();
        entry.putUUID("owner",Companions.holder(stack));
        entry.putString("role",Companions.role(stack));
        entries.put(Companions.id(stack).toString(),entry);
        ledger.setDirty();
    }

    /** Never transfer a serial while a second physical copy is known to be elsewhere. */
    boolean transferable(Player player,ItemStack stack) {
        UUID serial=Companions.id(stack);
        if(serial==null || !matches(stack) || ledger.reserved(serial.toString())) return false;
        var level=(ServerLevel)player.level();
        if(ledger.presence.offline(serial.toString()) || ledger.presence.anchored(level,serial)) return false;
        var inventory=player.getInventory();
        var search=new CompanionSearch(level,serial);
        for(int i=0;i<inventory.getContainerSize();i++) {
            var item=inventory.getItem(i);
            if(item!=stack && !search.find(item).isEmpty()) return false;
        }
        if(!search.find(player.getEnderChestInventory()).isEmpty()
                || !search.find(player.containerMenu.getCarried()).isEmpty()) return false;
        for(var other:CompanionSearch.onlinePlayers(level))
            if(other!=player && new CompanionSearch(level,serial).player(other)) return false;
        return true;
    }

    boolean owns(Player player,String id) {
        var entry=entries.getCompound(id);
        return !ledger.retired(id) && entry.hasUUID("owner") && player.getUUID().equals(entry.getUUID("owner"));
    }

    static boolean manages(Player player,UUID serial) {
        if(!(player.level() instanceof ServerLevel level) || !player.isAlive() || player.isSpectator()
                || !Companions.registered(player,serial)) return false;
        return CompanionLedger.get(level).registry.owns(player,serial.toString());
    }

    static boolean canRetire(Player player,UUID serial) {
        if(!manages(player,serial)) return false;
        var ledger=CompanionLedger.get((ServerLevel)player.level());
        return !ledger.safety.blocked(serial.toString()) && !ledger.reserved(serial.toString());
    }

    void forget(String id) { entries.remove(id); }
}
