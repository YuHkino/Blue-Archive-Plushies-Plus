package dev.bapp;

import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Once per ledger load. Repair only an unambiguous pre-index return; never reinterpret formal gifts. */
final class LegacyCustody {
    private LegacyCustody() {}

    static void migrate(CompanionLedger ledger,CompoundTag rows,CompoundTag pending,RegistryAccess registries) {
        for(String id:rows.getAllKeys()) {
            var row=rows.getCompound(id);
            if(row.getString("state").equals("transit")) {
                row.putString("state","unknown");
                ledger.setDirty();
            }
            if(row.contains("fromName") || row.contains("to")) continue;
            String field=row.contains("parcel")?"parcel":"backup";
            if(!row.contains(field)) continue;
            var stack=ItemStack.parseOptional(registries,row.getCompound(field));
            if(stack.isEmpty() || !id.equals(ServiceDesk.key(stack)) || !ledger.registry.matches(stack)
                    || !row.getString("role").equals(Companions.role(stack))) {
                ledger.safety.hold(id,"invalid_return");
                continue;
            }
            var holder=Companions.holder(stack);
            if(holder==null || holder.toString().equals(row.getString("owner"))) continue;
            row.putString("owner",holder.toString());
            if(row.contains("parcel")) row.putString("ticket",UUID.randomUUID().toString());
            else row.remove("ticket");
            ledger.setDirty();
        }
        var seen=new HashSet<String>();
        var moved=new HashMap<String,ListTag>();
        for(String key:new ArrayList<>(pending.getAllKeys())) {
            if(!(pending.get(key) instanceof ListTag queue) || !queue.isEmpty() && queue.getElementType()!=Tag.TAG_COMPOUND)
                throw new IllegalStateException("Cannot migrate unreadable queue "+key);
            for(int i=queue.size()-1;i>=0;i--) {
                var entry=queue.getCompound(i);
                var stack=ItemStack.parseOptional(registries,entry.getCompound("item"));
                if(!ledger.registry.matches(stack)) continue;
                if(Companions.id(stack)!=null) {
                    String id=ServiceDesk.key(stack);
                    if(!seen.add(id) || rows.getCompound(id).contains("parcel")) {
                        ledger.safety.hold(id,"duplicate_parcels");
                        continue;
                    }
                }
                var holder=Companions.holder(stack);
                if(holder==null || holder.toString().equals(key)) continue;
                moved.computeIfAbsent(holder.toString(),unused->new ListTag()).add(entry);
                queue.remove(i);
                ledger.setDirty();
            }
            if(queue.isEmpty()) pending.remove(key);
        }
        for(var entry:moved.entrySet()) {
            var queue=pending.getList(entry.getKey(),Tag.TAG_COMPOUND);
            queue.addAll(entry.getValue());
            pending.put(entry.getKey(),queue);
        }
    }
}
