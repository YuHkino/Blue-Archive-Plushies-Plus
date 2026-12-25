package dev.bapp;

import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Detached death/void/timeout returns. Index the existing NBT once, never scan the queue per item tick. */
final class ReturnQueue {
    private final CompanionLedger ledger;
    private final CompoundTag pending;
    private final Set<String> reserved=new HashSet<>();
    private boolean indexed;
    private final DeathGuard deaths=new DeathGuard();

    ReturnQueue(CompanionLedger ledger,CompoundTag pending) {
        this.ledger=ledger;
        this.pending=pending;
    }

    CompoundTag save() { return pending.copy(); }
    boolean contains(String id) { return reserved.contains(id); }

    void index(RegistryAccess registries) {
        if(indexed) return;
        indexed=true;
        ledger.desk.migrate(pending,registries);
        for(String key:pending.getAllKeys()) {
            var queue=pending.getList(key,Tag.TAG_COMPOUND);
            for(int i=0;i<queue.size();i++) {
                var stack=ItemStack.parseOptional(registries,queue.getCompound(i).getCompound("item"));
                var serial=Companions.id(stack);
                if(serial!=null && !ledger.retired(serial.toString())
                        && Companions.generation(stack)==ledger.generation(serial.toString())) reserved.add(serial.toString());
            }
        }
    }

    boolean enqueue(ItemEntity drop,UUID owner,String reason) {
        var stack=drop.getItem();
        if(owner==null || drop.isRemoved() || !ledger.registry.matches(stack)) return false;
        UUID holder=Companions.holder(stack);
        if(holder!=null && !holder.equals(owner)) return false;
        index(drop.level().registryAccess());
        UUID serial=Companions.id(stack);
        if(serial!=null && ledger.reserved(serial.toString())) return false;
        var entry=new CompoundTag();
        entry.put("item",stack.save(drop.level().registryAccess()));
        if("death".equals(reason)) DeathGuard.mark(entry,drop);
        entry.putString("reason","death".equals(reason)?"returned":reason);
        if(serial!=null && !ledger.journal.begin(serial.toString(),"enqueue",owner,entry.getCompound("item"))) return false;
        String key=owner.toString();
        var queue=pending.getList(key,Tag.TAG_COMPOUND);
        queue.add(entry);
        pending.put(key,queue);
        if(serial!=null) reserved.add(serial.toString());
        ledger.registry.observe(stack);
        ledger.desk.acquired(stack);
        if(serial!=null) ledger.journal.commit(serial.toString(),null);
        ledger.setDirty();
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }

    /** Only the exact duplicate of an operator-confirmed, physically held death return can be settled. */
    boolean identicalDeath(Player player,ItemStack chosen,boolean settle) {
        String key=player.getStringUUID();
        var queue=pending.getList(key,Tag.TAG_COMPOUND);
        for(int i=0;i<queue.size();i++) {
            var entry=queue.getCompound(i);
            if(!entry.contains("deathWorld")) continue;
            var saved=ItemStack.parseOptional(player.registryAccess(),entry.getCompound("item"));
            if(!ItemStack.matches(saved,chosen)) continue;
            if(settle) {
                queue.remove(i);
                if(queue.isEmpty()) pending.remove(key);
                reserved.remove(ServiceDesk.key(chosen));
                ledger.setDirty();
            }
            return true;
        }
        return false;
    }

    ItemStack stored(Player owner,String id) {
        var queue=pending.getList(owner.getStringUUID(),Tag.TAG_COMPOUND);
        ItemStack found=ItemStack.EMPTY;
        for(int i=0;i<queue.size();i++) {
            var item=ItemStack.parseOptional(owner.registryAccess(),queue.getCompound(i).getCompound("item"));
            if(!id.equals(ServiceDesk.key(item))) continue;
            if(!found.isEmpty()) return ItemStack.EMPTY;
            found=item;
        }
        return found;
    }

    void describeDeath(Player player,List<CompoundTag> list) {
        var queue=pending.getList(player.getStringUUID(),Tag.TAG_COMPOUND);
        for(int i=0;i<queue.size();i++) {
            var entry=queue.getCompound(i);
            if(!entry.contains("deathWorld")) continue;
            var stack=ItemStack.parseOptional(player.registryAccess(),entry.getCompound("item"));
            if(Companions.id(stack)==null) continue;
            String id=ServiceDesk.key(stack);
            var view=new CompoundTag();
            view.putString("id",id);
            view.putString("role",Companions.role(stack));
            view.putString("world",entry.getString("deathWorld"));
            view.putString("pos",net.minecraft.core.BlockPos.of(entry.getLong("deathPos")).toShortString());
            view.putString("state",ledger.safety.blocked(id)?"conflict":"death");
            list.add(view);
        }
    }

    void deliver(Player player) {
        String key=player.getStringUUID();
        if(!pending.contains(key) || !player.isAlive() || player.isSpectator()) return;
        index(player.registryAccess());
        var queue=pending.getList(key,Tag.TAG_COMPOUND);
        for(int i=queue.size()-1;i>=0;i--) {
            int slot=player.getInventory().getFreeSlot();
            if(slot<0) return;
            var entry=queue.getCompound(i);
            var stack=ItemStack.parseOptional(player.registryAccess(),entry.getCompound("item"));
            if(!ledger.registry.matches(stack)) continue;
            var holder=Companions.holder(stack);
            if(holder!=null && !player.getUUID().equals(holder)) continue;
            var serial=Companions.id(stack);
            if(serial!=null) {
                String id=serial.toString();
                if(!reserved.contains(id) || ledger.desk.occupied(id)
                        || ledger.presence.offline(id) || deaths.waiting(player,id,entry,ledger)
                        || ledger.presence.anchored((net.minecraft.server.level.ServerLevel)player.level(),serial)
                        || CompanionSearch.carried(player,id)) continue;
                if(!ledger.journal.begin(id,"deliver",player.getUUID(),entry.getCompound("item"))) return;
                reserved.remove(id);
            }
            player.getInventory().setItem(slot,stack);
            queue.remove(i);
            if(serial!=null) ledger.journal.commit(serial.toString(),player);
            ledger.setDirty();
            Companions.event(player,stack,entry.getString("reason"));
        }
        if(queue.isEmpty()) pending.remove(key);
    }
}
