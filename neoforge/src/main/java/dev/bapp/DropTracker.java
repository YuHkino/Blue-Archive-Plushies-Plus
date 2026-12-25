package dev.bapp;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import static dev.bapp.ServiceDesk.key;

/** Ground sightings are replaceable. Detached parcels are never modified by entity callbacks. */
final class DropTracker {
    private static final String TRACKED_ID=Bapp.ID+":tracked_id";
    private final CompanionLedger ledger;
    private final CompoundTag rows;

    DropTracker(CompanionLedger ledger,CompoundTag rows) {
        this.ledger=ledger;
        this.rows=rows;
    }

    static void locate(CompoundTag row,ItemEntity drop) {
        row.putString("world",drop.level().dimension().location().toString());
        row.putLong("block",drop.blockPosition().asLong());
        row.putString("pos",drop.blockPosition().toShortString());
        row.putLong("day",1+drop.level().getServer().overworld().getDayTime()/24000);
    }

    void watch(ItemEntity drop,ItemStack stack,UUID owner) {
        if(owner==null || Companions.id(stack)==null || !ledger.registry.matches(stack)) return;
        String id=key(stack);
        if(ledger.reserved(id) || ledger.journal.returnedSource(id,drop.getUUID())) {
            ledger.safety.hold(id,"returned_source");
            return;
        }
        ledger.registry.observe(stack);
        var row=rows.getCompound(id);
        drop.getPersistentData().putString(TRACKED_ID,id);
        boolean first=!"ground".equals(row.getString("state")) || !drop.getStringUUID().equals(row.getString("entity"));
        if(!first && row.getString("pos").equals(drop.blockPosition().toShortString())
                && row.getString("world").equals(drop.level().dimension().location().toString())) return;
        if(first) {
            row=new CompoundTag();
            row.putString("entity",drop.getStringUUID());
            row.putString("owner",owner.toString());
            row.putString("role",Companions.role(stack));
            row.putString("state","ground");
            row.put("backup",stack.save(drop.level().registryAccess()));
            rows.put(id,row);
        }
        locate(row,drop);
        ledger.setDirty();
    }

    void invalidate(ServerLevel level,UUID serial) {
        String entity=rows.getCompound(serial.toString()).getString("entity");
        if(!JournalFiles.canonical(entity)) return;
        for(var world:level.getServer().getAllLevels()) {
            if(world.getEntity(UUID.fromString(entity)) instanceof ItemEntity drop
                    && serial.equals(Companions.id(drop.getItem()))) {
                drop.setItem(ItemStack.EMPTY);
                drop.discard();
            }
        }
    }

    void transition(String id,String entity,String state) {
        var row=rows.getCompound(id);
        if(row.contains("parcel") || !entity.equals(row.getString("entity"))) return;
        row.putString("state",state);
        ledger.setDirty();
    }

    void leave(ServerLevel level,ItemEntity drop) {
        if(drop.getRemovalReason()==null) return;
        if(!drop.getRemovalReason().shouldDestroy()) {
            ledger.transit.leave(level,drop,ledger);
            return;
        }
        var stack=drop.getItem();
        boolean emptied=stack.isEmpty();
        String id=emptied ? drop.getPersistentData().getString(TRACKED_ID) : key(stack);
        if(id.isEmpty() || "null".equals(id) || ledger.reserved(id) || ledger.retired(id)) return;
        var row=rows.getCompound(id);
        boolean tracked=drop.getStringUUID().equals(row.getString("entity"));
        if(!tracked && (emptied || row.contains("entity"))) return;
        if(emptied) {
            if(!row.contains("backup")) return;
            stack=ItemStack.parseOptional(level.registryAccess(),row.getCompound("backup"));
        }
        if(!ledger.registry.matches(stack) || !id.equals(key(stack))) return;
        if(CompanionSearch.transferred(level,id,drop.blockPosition())) {
            if(tracked) {
                rows.remove(id);
                ledger.setDirty();
            }
            return;
        }
        if(!emptied) {
            UUID owner=ServiceDesk.owner(drop);
            if(owner==null) return;
            ledger.registry.observe(stack);
            row.putString("entity",drop.getStringUUID());
            row.putString("owner",owner.toString());
            row.putString("role",Companions.role(stack));
            row.put("backup",stack.save(level.registryAccess()));
        }
        row.putString("state","unknown");
        if(!row.contains("ticket")) row.putString("ticket",UUID.randomUUID().toString());
        locate(row,drop);
        rows.put(id,row);
        ledger.setDirty();
    }
}
