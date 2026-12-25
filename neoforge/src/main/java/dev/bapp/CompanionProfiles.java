package dev.bapp;

import dev.bapp.core.Memories;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import static dev.bapp.Companions.*;

/** Builds a private, paginated view. Neither the identity registry nor the presence index leaves the server. */
final class CompanionProfiles {
    private CompanionProfiles() {}

    private static boolean sentBy(CompoundTag total,String owner) {
        var gifts=total.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
        for(int i=0;i<gifts.size();i++) if(owner.equals(gifts.getCompound(i).getString("owner"))) return true;
        return false;
    }
    private static boolean readable(CompanionLedger ledger,String id) {
        if(ledger.retired(id)) return false;
        try { return UUID.fromString(id).toString().equals(id); }
        catch(IllegalArgumentException invalid) { return false; }
    }
    static HandbookItem.Cursor header(Player player,int messages) {
        var all=records(player);
        var ledger=ledger(player);
        int count=0;
        String featured="";
        boolean starred=false;
        for(String id:all.getAllKeys()) {
            if(!readable(ledger,id)) continue;
            count++;
            if(starred) continue;
            starred=starred(player,UUID.fromString(id));
            if(starred || featured.isEmpty()) featured=all.getCompound(id).getString("role");
        }
        if(!Bapp.PLUSHIES.containsKey(featured)) featured="";
        return new HandbookItem.Cursor(HandbookItem.Progress.Reply.OPEN,0,count,0,messages,0,featured);
    }

    static HandbookItem.Page query(Player p,int requested,Query query) {
        var all=records(p);
        var ledger=ledger(p);
        var held=new HashSet<String>();
        for(int i=0;i<p.getInventory().getContainerSize();i++) {
            var stack=p.getInventory().getItem(i);
            if(stack.getItem() instanceof PlushItem && !DollKind.standard(stack) && ServiceDesk.permitted(p,stack)) {
                acquire(p,stack);
                String key=String.valueOf(id(stack));
                if(all.contains(key) && p.getUUID().equals(holder(stack))) {
                    held.add(key);
                    syncName(all.getCompound(key),stack);
                }
            }
        }
        var matches=all.getAllKeys().stream()
            .filter(k->readable(ledger,k))
            .filter(k->!query.carried() || held.contains(k))
            .filter(k->query.matches(k,all.getCompound(k)))
            .filter(k->!query.sent() || CompanionEvents.history() && sentBy(ledger.view(k),p.getStringUUID()))
            .sorted(Comparator.comparing((String k)->!starred(p,UUID.fromString(k)))
                .thenComparing(Comparator.comparing((String k)->query.order()==Order.RECENT && !held.contains(k))
                .thenComparing(Comparator.comparingLong((String k)->query.score(all.getCompound(k))).reversed())
                .thenComparing(k->k))).toList();
        int index=HandbookItem.index(requested,matches.size());
        long today=day(p);
        var rows=matches.stream()
            .skip(index/64*64).limit(64).map(k->{
                var r=all.getCompound(k).copy();
                r.remove("worlds");
                r.putString("serial",k.substring(0,Math.min(8,k.length())));
                r.putString("shortId",shortId(UUID.fromString(k)));
                r.putString("fullSerial",k);
                r.putBoolean("carried",held.contains(k));
                r.putBoolean("managed",ledger.registry.owns(p,k));
                r.putBoolean("canRetire",r.getBoolean("managed") && !ledger.safety.blocked(k) && !ledger.reserved(k));
                r.putBoolean("starred",starred(p,UUID.fromString(k)));
                var milestones=Memories.anniversaries(r.getCompound("memories").getLong("met"),today);
                if(!milestones.isEmpty()) r.putIntArray("anniversaries",milestones);
                var source=ledger.view(k);
                var total=new CompoundTag();
                for(String field:source.getAllKeys())
                    if(!field.equals("gifts") && !field.equals("worlds")) total.put(field,source.get(field).copy());
                var gifts=source.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
                total.putInt("giftCount",gifts.size()+source.getInt("unlistedGifts"));
                var recent=new net.minecraft.nbt.ListTag();
                for(int i=CompanionEvents.history()?gifts.size()-1:-1;i>=0 && recent.size()<8;i--) {
                    var letter=gifts.getCompound(i);
                    if(!p.getStringUUID().equals(letter.getString("owner")) &&
                            !p.getStringUUID().equals(letter.getString("to"))) continue;
                    letter=letter.copy();
                    letter.remove("owner");
                    letter.remove("to");
                    recent.add(letter);
                }
                total.put("gifts",recent);
                total.putInt("dimensions",source.getCompound("worlds").size());
                r.put("total",total);
                return r;
            }).toList();
        return new HandbookItem.Page(rows,index,matches.size());
    }
}
