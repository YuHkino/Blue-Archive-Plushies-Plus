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
        partners(p,page,data,"",Set.of());
    }

    private record Match(UUID id,long value) {}
    static void partners(Player p,int page,CompoundTag data,String query,Set<String> roles) {
        var ledger=FabricLedger.get((ServerLevel)p.level());
        var rows=new ListTag();
        int count=0,mode=data.getInt("order");
        String owner=p.getUUID().toString();
        var held=new LinkedHashSet<UUID>();
        if(data.getBoolean("carried")) {
            for(int i=0;i<p.getInventory().getContainerSize();i++) {
                var stack=p.getInventory().getItem(i);
                if(PartnerLife.owned(p,stack)) held.add(FabricPartners.id(stack));
            }
        }
        boolean gifted=data.getBoolean("gifted");
        Iterable<UUID> ids=gifted?ledger.sentBy(p.getUUID()):data.getBoolean("carried")?held:ledger.ownedBy(p.getUUID());
        var sorted=new ArrayList<Match>();
        for(UUID id:ids) {
            var record=ledger.identity(id);
            if(record.isEmpty() || (data.getBoolean("carried") && !held.contains(id))) continue;
            var r=record.getCompound("profiles").getCompound(owner);
            String role=record.getString("role");
            if(!query.isEmpty() && !roles.contains(role) && !role.contains(query) && !id.toString().contains(query)
                    && !r.getString("name").toLowerCase(Locale.ROOT).contains(query)
                    && !CompanionIdentity.shortId(id).toLowerCase(Locale.ROOT).contains(query)) continue;
            long value=switch(mode) {
                case 1->r.getLong("second");
                case 2->r.getInt("bond");
                case 3->r.getLong("time");
                case 4->r.getCompound("memories").getLong("met");
                default->0;
            };
            sorted.add(new Match(id,value));
        }
        if(mode>0) sorted.sort(Comparator.comparingLong(Match::value).reversed());
        page=Math.min(page,Math.max(0,(sorted.size()-1)/SIZE));
        for(var match:sorted) {
            var id=match.id();
            if(count++<page*SIZE) continue;
            if(rows.size()==SIZE) { data.putBoolean("more",true); break; }
            var identity=ledger.identity(id);
            var profile=identity.getCompound("profiles").getCompound(p.getUUID().toString());
            var row=new CompoundTag();
            row.putUUID("id",id);
            row.putString("role",identity.getString("role"));
            if(profile.getString("name").length()<=64) row.putString("name",profile.getString("name"));
            row.putInt("bond",profile.getInt("bond"));
            row.putLong("time",profile.getLong("time"));
            row.putDouble("meters",profile.getDouble("meters"));
            if(!p.getUUID().equals(identity.getUUID("owner"))) row.putBoolean("away",true);
            else if(PartnerLife.history()) {
                row.putBoolean("history",true);
                for(String key:java.util.List.of("hug","music","rescue","gifts"))
                    row.putLong(key,identity.getLong(key));
                for(String key:java.util.List.of("wither","end_city")) {
                    row.putLong(key,profile.getCompound("adventures").getLong(key));
                    if(identity.getLong(key)>0) row.putLong("legacy_"+key,identity.getLong(key));
                }
                row.putLong("totalTime",identity.contains("totalTime")?identity.getLong("totalTime"):profile.getLong("time"));
                row.putDouble("totalMeters",identity.contains("totalMeters")?identity.getDouble("totalMeters"):profile.getDouble("meters"));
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
