package dev.bapp;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/** Expose only the requesting player's fields. No serialized stacks, receipts or other profiles. */
final class TabletPages {
    static final int SIZE=32;

    static void mail(Player p,int page,boolean history,CompoundTag data) {
        var ledger=FabricLedger.get((ServerLevel)p.level());
        var rows=new ListTag();
        data.putInt("page",page);
        data.put("rows",rows);
        if(history) {
            data.putBoolean("history",true);
            for(var entry:ledger.history.getList(p.getUUID().toString(),10)) {
                var m=(CompoundTag)entry;
                rows.add(letter(m,m.getUUID("serial")));
            }
            return;
        }
        int count=0;
        for(String key:ledger.parcels.getAllKeys()) {
            var m=ledger.parcels.getCompound(key);
            boolean incoming=p.getUUID().equals(m.getUUID("to"));
            if(!incoming && !p.getUUID().equals(m.getUUID("from"))) continue;
            if(count++<page*SIZE) continue;
            if(rows.size()==SIZE) { data.putBoolean("more",true); break; }
            var id=UUID.fromString(key);
            var row=letter(m,id);
            row.putString("role",ledger.identity(id).getString("role"));
            row.putBoolean("incoming",incoming);
            row.putBoolean("gift","gift".equals(m.getString("kind")));
            row.putBoolean("pending",m.hasUUID("ticket"));
            rows.add(row);
        }
    }

    private static CompoundTag letter(CompoundTag m,UUID id) {
        var row=new CompoundTag();
        row.putUUID("id",id);
        for(String key:List.of("sender","recipient","note","color"))
            row.putString(key,m.getString(key));
        return row;
    }
    static void partners(Player p,int page,CompoundTag data) {
        var ledger=FabricLedger.get((ServerLevel)p.level());
        var rows=new ListTag();
        int count=0;
        for(UUID id:ledger.ownedBy(p.getUUID())) {
            if(count++<page*SIZE) continue;
            if(rows.size()==SIZE) { data.putBoolean("more",true); break; }
            var identity=ledger.identity(id);
            var profile=identity.getCompound("profiles").getCompound(p.getUUID().toString());
            var row=new CompoundTag();
            row.putUUID("id",id);
            row.putString("role",identity.getString("role"));
            row.putInt("bond",profile.getInt("bond"));
            row.putLong("time",profile.getLong("time"));
            row.putDouble("meters",profile.getDouble("meters"));
            var memories=profile.getCompound("memories");
            var events=new CompoundTag();
            for(String key:memories.getAllKeys())
                if(events.size()<64 && key.matches("[a-z0-9_]{1,32}")) events.putLong(key,memories.getLong(key));
            row.put("memories",events);
            rows.add(row);
        }
        data.putInt("page",page);
        data.put("rows",rows);
    }
}
