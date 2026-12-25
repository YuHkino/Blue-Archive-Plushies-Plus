package dev.bapp;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

/** One overworld ledger across dimensions. Only detached drops go into the return queue. */
public final class CompanionLedger extends SavedData {
    private final CompoundTag totals, retired, generations;
    final CompoundTag quarantine;
    public final ServiceDesk desk;
    final CompanionRegistry registry;
    final CompanionSafety safety;
    final CompanionJournal journal;
    final CompanionCopies copies=new CompanionCopies(this);
    final ReturnQueue returns;
    final CompanionPresence presence;
    final CompanionTransit transit=new CompanionTransit();
    public CompanionLedger() { this(new CompoundTag()); }
    public CompanionLedger(CompoundTag root) {
        SaveFormat.check(root);
        quarantine=root.getCompound("quarantine");
        if(!root.contains("storage_schema") || !root.getCompound("roles").equals(RoleLifecycle.history())) setDirty();
        safety=new CompanionSafety(this,root.getCompound("holds"));
        journal=new CompanionJournal(this,root.getCompound("receipts"));
        presence=new CompanionPresence(this,root);
        registry=new CompanionRegistry(this,root.getCompound("identities"));
        desk=new ServiceDesk(this,root.getCompound("desk"));
        totals=root.getCompound("totals");
        returns=new ReturnQueue(this,root.getCompound("pending"));
        retired=root.getCompound("retired");
        generations=root.getCompound("generations");
    }
    public static CompanionLedger get(ServerLevel level) {
        var ledger=level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(()->SaveFormat.fresh(level.getServer()),(tag,provider)->new CompanionLedger(tag)),Bapp.ID+"_companions");
        ledger.journal.attach(level);
        ledger.returns.index(level.registryAccess());
        return ledger;
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider) {
        SaveFormat.stamp(root);
        root.put("quarantine",quarantine.copy());
        presence.save(root);
        root.put("holds",safety.save());
        root.put("receipts",journal.save());
        root.put("identities",registry.save());
        root.put("desk",desk.save());
        root.put("totals",totals.copy());
        root.put("pending",returns.save());
        root.put("retired",retired.copy());
        root.put("generations",generations.copy());
        return root;
    }
    int retiredCount() { return retired.size(); }
    int cleanup(boolean apply) { return returns.clean(apply)+presence.clean(apply); }
    CompoundTag edit(String id) {
        setDirty();
        return Companions.child(totals,id);
    }
    CompoundTag view(String id) { return totals.getCompound(id); }
    public boolean retired(String id) { return retired.getBoolean(id); }
    void retire(String id) { retired.putBoolean(id,true); setDirty(); }
    long generation(String id) { return Math.max(0,generations.getLong(id)); }
    void reconcileGeneration(String id,long actual) {
        if(actual<generation(id)) throw new IllegalArgumentException("Generation rollback");
        generations.putLong(id,actual);
        setDirty();
    }
    void advance(String id) {
        generations.putLong(id,Math.incrementExact(generation(id)));
        setDirty();
    }
    void eraseWorldRecord(String id) { registry.forget(id); presence.forget(id); totals.remove(id); desk.eraseSerial(id); setDirty(); }
    boolean reserved(String id) { return desk.occupied(id) || returns.contains(id); }

    public boolean recover(ItemEntity drop,UUID owner,String reason) {
        return returns.enqueue(drop,owner,reason);
    }
    public void deliver(Player player) { returns.deliver(player); }
}
