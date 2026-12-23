package dev.bapp;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** One overworld ledger across dimensions. Only detached drops go into the return queue. */
public final class CompanionLedger extends SavedData {
    private final CompoundTag totals, pending, retired, generations;
    public final ServiceDesk desk;
    public CompanionLedger() { this(new CompoundTag()); }
    public CompanionLedger(CompoundTag root) {
        desk=new ServiceDesk(this,root.getCompound("desk"));
        totals=root.getCompound("totals");
        pending=root.getCompound("pending");
        retired=root.getCompound("retired");
        generations=root.getCompound("generations");
    }
    public static CompanionLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(CompanionLedger::new,(tag,provider)->new CompanionLedger(tag)),Bapp.ID+"_companions");
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider) {
        root.put("desk",desk.save());
        root.put("totals",totals.copy());
        root.put("pending",pending.copy());
        root.put("retired",retired.copy());
        root.put("generations",generations.copy());
        return root;
    }
    CompoundTag edit(String id) {
        setDirty();
        return Companions.child(totals,id);
    }
    CompoundTag view(String id) { return totals.getCompound(id); }
    public boolean retired(String id) { return retired.getBoolean(id); }
    void retire(String id) { retired.putBoolean(id,true); setDirty(); }
    long generation(String id) { return Math.max(0,generations.getLong(id)); }
    long nextGeneration(String id,long snapshotGeneration) {
        long current=Math.max(generation(id),Math.max(0,snapshotGeneration));
        if(current==Long.MAX_VALUE) return -1;
        long next=current+1;
        generations.putLong(id,next);
        setDirty();
        return next;
    }
    void eraseWorldRecord(String id) { totals.remove(id); desk.eraseSerial(id); setDirty(); }
    void erasePending(String id,net.minecraft.core.RegistryAccess registries) {
        for(String owner:new ArrayList<>(pending.getAllKeys())) {
            var rows=pending.getList(owner,Tag.TAG_COMPOUND);
            for(int i=rows.size()-1;i>=0;i--) {
                var stack=ItemStack.parseOptional(registries,rows.getCompound(i).getCompound("item"));
                if(id.equals(Objects.toString(Companions.id(stack),""))) rows.remove(i);
            }
            if(rows.isEmpty()) pending.remove(owner); else pending.put(owner,rows);
        }
        setDirty();
    }

    public boolean recover(ItemEntity drop,UUID owner,String reason) {
        if (owner==null || drop.isRemoved() || !(drop.getItem().getItem() instanceof PlushItem)) return false;
        desk.acquired(drop.getItem());
        String key=owner.toString();
        var queue=pending.getList(key,Tag.TAG_COMPOUND);
        var entry=new CompoundTag();
        entry.put("item",drop.getItem().save(drop.level().registryAccess()));
        entry.putString("reason",reason);
        queue.add(entry);
        pending.put(key,queue);
        setDirty();
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }
    public void deliver(Player player) {
        String key=player.getStringUUID();
        if (!pending.contains(key) || !player.isAlive() || player.isSpectator()) return;
        var queue=pending.getList(key,Tag.TAG_COMPOUND);
        for (int i=queue.size()-1;i>=0;i--) {
            int slot=player.getInventory().getFreeSlot();
            if (slot<0) return;
            var entry=queue.getCompound(i);
            var stack=ItemStack.parseOptional(player.registryAccess(),entry.getCompound("item"));
            if (!(stack.getItem() instanceof PlushItem)) continue;
            player.getInventory().setItem(slot,stack);
            queue.remove(i);
            setDirty();
            Companions.event(player,stack,entry.getString("reason"));
        }
        if (queue.isEmpty()) pending.remove(key);
    }
}
