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
                if(!data.getBoolean("sentOnly") || m.getBoolean("sent")) rows.add(letter(m,m.getUUID("serial")));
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
        Iterable<UUID> ids=ledger.ownedBy(p.getUUID());
        int mode=data.getInt("order");
        if(mode==4) {
            var carried=new LinkedHashSet<UUID>();
            for(int i=0;i<p.getInventory().getContainerSize();i++) {
                var stack=p.getInventory().getItem(i);
                if(PartnerLife.owned(p,stack)) carried.add(FabricPartners.id(stack));
            }
            ids=carried;
        } else if(mode>=1 && mode<=3) {
            var sorted=new ArrayList<UUID>();
            ids.forEach(sorted::add);
            String key=switch(mode) { case 1->"second"; case 2->"bond"; default->"time"; };
            String owner=p.getUUID().toString();
            sorted.sort(Comparator.<UUID>comparingLong(id->ledger.identity(id).getCompound("profiles")
                    .getCompound(owner).getLong(key)).reversed());
            ids=sorted;
        }
        for(UUID id:ids) {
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
            if(PartnerLife.history()) {
                row.putBoolean("history",true);
                for(String key:java.util.List.of("hug","music","rescue","gifts","wither","end_city"))
                    row.putLong(key,identity.getLong(key));
                row.putLong("totalTime",Math.max(identity.getLong("totalTime"),profile.getLong("time")));
                row.putDouble("totalMeters",Math.max(identity.getDouble("totalMeters"),profile.getDouble("meters")));
                for(String key:java.util.List.of("maker","made"))
                    if(identity.getString(key).length()<=32) row.putString(key,identity.getString(key));
            }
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
