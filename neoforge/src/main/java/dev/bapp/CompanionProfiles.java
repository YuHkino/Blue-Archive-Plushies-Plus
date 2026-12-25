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
    static HandbookItem.Page query(Player p,int requested,Query query) {
        var all=records(p);
        var ledger=ledger(p);
        var held=new HashSet<String>();
        for(int i=0;i<p.getInventory().getContainerSize();i++) {
            var stack=p.getInventory().getItem(i);
            if(stack.getItem() instanceof PlushItem && ServiceDesk.permitted(p,stack)) {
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
            .filter(k->!query.sent() || sentBy(ledger.view(k),p.getStringUUID()))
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
                var total=ledger.view(k).copy();
                var gifts=total.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
                total.putInt("giftCount",gifts.size());
                var recent=new net.minecraft.nbt.ListTag();
                for(int i=gifts.size()-1;i>=0 && recent.size()<8;i--) {
                    var letter=gifts.getCompound(i);
                    if(!p.getStringUUID().equals(letter.getString("owner")) &&
                            !p.getStringUUID().equals(letter.getString("to"))) continue;
                    letter.remove("owner");
                    letter.remove("to");
                    recent.add(letter);
                }
                total.put("gifts",recent);
                total.putInt("dimensions",total.getCompound("worlds").size());
                total.remove("worlds");
                r.put("total",total);
                return r;
            }).toList();
        return new HandbookItem.Page(rows,index,matches.size());
    }
}
