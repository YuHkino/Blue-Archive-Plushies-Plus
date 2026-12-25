package dev.bapp;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Only a detached stack may be claimed. Sightings alone never grant an item. */
public final class ServiceDesk {
    final DropTracker drops;
    private final CompoundTag rows;
    private final Map<String,String> tickets=new HashMap<>();

    private void indexTicket(String id,CompoundTag row) {
        if(!row.contains("parcel") || !row.contains("ticket")) return;
        var other=tickets.putIfAbsent(row.getString("ticket"),id);
        if(other!=null && !other.equals(id)) {
            ledger.safety.hold(other,"duplicate_ticket");
            ledger.safety.hold(id,"duplicate_ticket");
        }
    }
    private final CompanionLedger ledger;
    ServiceDesk(CompanionLedger ledger,CompoundTag data) {
        this.ledger=ledger;
        rows=data;
        drops=new DropTracker(ledger,rows);
        for(String id:rows.getAllKeys()) indexTicket(id,rows.getCompound(id));
    }
    int size() { return rows.size(); }
    CompoundTag save() { return rows.copy(); }
    void migrate(CompoundTag pending,net.minecraft.core.RegistryAccess registries) {
        LegacyCustody.migrate(ledger,rows,pending,registries);
        tickets.clear();
        for(var key:rows.getAllKeys()) indexTicket(key,rows.getCompound(key));
    }
    public static ServiceDesk of(Player p) { return CompanionLedger.get((ServerLevel)p.level()).desk; }
    static boolean permitted(Player p,ItemStack stack) {
        if(!(stack.getItem() instanceof PlushItem) || p.level().isClientSide || DollKind.standard(stack)) return true;
        var ledger=CompanionLedger.get((ServerLevel)p.level());
        var serial=Companions.id(stack);
        if(!ledger.registry.matches(stack) || serial!=null && ledger.reserved(serial.toString())) return false;
        if(!CompanionEvents.BIND.get()) return true;
        var owner=Companions.holder(stack);
        return owner==null || p.getUUID().equals(owner);
    }
    public static void picked(ItemEntityPickupEvent.Post event) {
        var original=event.getOriginalStack();
        var player=event.getPlayer();
        if(!(original.getItem() instanceof PlushItem) || !event.getCurrentStack().isEmpty()
                || !(player.level() instanceof ServerLevel) || Companions.id(original)==null) return;
        // Post supplies a defensive copy. Update the stack actually accepted by the inventory.
        var inventory=player.getInventory();
        for(int slot=0;slot<inventory.getContainerSize();slot++) {
            var stack=inventory.getItem(slot);
            if(!ItemStack.matches(original,stack) || !permitted(player,stack)) continue;
            Companions.carriedBy(player,stack);
            Companions.reactivate(player,stack);
            Companions.acquire(player,stack);
            of(player).acquired(stack);
            inventory.setChanged();
            return;
        }
    }
    public static void joined(EntityJoinLevelEvent event) {
        if(event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity drop
                && drop.getItem().getItem() instanceof PlushItem && !DollKind.standard(drop.getItem())) {
            var ledger=CompanionLedger.get(level);
            ledger.transit.checkAnchor(Companions.id(drop.getItem()));
            ledger.desk.drops.watch(drop,drop.getItem(),owner(drop));
        }
    }
    public static void pickup(ItemEntityPickupEvent.Pre e) {
        var stack=e.getItemEntity().getItem();
        if(!(stack.getItem() instanceof PlushItem) || DollKind.standard(stack)) return;
        if(!permitted(e.getPlayer(),stack))
            e.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
        else Companions.ensureSerial(e.getPlayer(),stack);
    }
    public static void breaking(BlockEvent.BreakEvent e) {
        if(e.getLevel().getBlockEntity(e.getPos()) instanceof PlushEntity plush && !plush.allowed(e.getPlayer()))
            e.setCanceled(true);
    }
    static String key(ItemStack s) { return String.valueOf(Companions.id(s)); }
    void acquired(ItemStack stack) {
        if(Companions.id(stack)==null) return;
        String id=key(stack);
        if(!rows.contains(id) || !ledger.registry.matches(stack)) return;
        var row=rows.getCompound(id);
        if(!row.contains("parcel")) {
            rows.remove(id);
            ledger.setDirty();
        }
    }
    static UUID owner(ItemEntity drop) {
        var holder=Companions.holder(drop.getItem());
        if(holder!=null) return holder;
        return drop.getOwner() instanceof Player p ? p.getUUID() : Companions.custodian(drop.getItem());
    }
    public static void expire(net.neoforged.neoforge.event.entity.item.ItemExpireEvent event) {
        var drop=event.getEntity();
        if(event.getExtraLife()>0 || !(drop.level() instanceof ServerLevel level)
                || !(drop.getItem().getItem() instanceof PlushItem) || DollKind.standard(drop.getItem())) return;
        var ledger=CompanionLedger.get(level);
        UUID owner=owner(drop);
        if(owner==null) return;
        boolean stored=CompanionEvents.AUTO.get() || Companions.id(drop.getItem())==null
                ? ledger.recover(drop,owner,"returned") : ledger.desk.deposit(drop,owner);
        if(!stored && !drop.isRemoved()) event.addExtraLife(200);
    }
    public static void leave(EntityLeaveLevelEvent e) {
        if(e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof ItemEntity drop
                && !DollKind.standard(drop.getItem()) && (drop.getItem().getItem() instanceof PlushItem || drop.getItem().isEmpty()))
            CompanionLedger.get(level).desk.drops.leave(level,drop);
    }
    static String name(Player p) { return p.getGameProfile().getName(); }
    boolean occupied(String id) { return rows.getCompound(id).contains("parcel"); }
    void eraseSerial(String id) { rows.remove(id); ledger.setDirty(); }
    private static int boxes(Player p) {
        for(int i=0;i<36;i++) if(p.getInventory().getItem(i).is(Bapp.GIFT.get())) return i;
        return -1;
    }
    public boolean send(Player from,Player to,String note,int color,String expected) {
        var stack=from.getOffhandItem();
        int box=boxes(from);
        if(from.getUUID().equals(to.getUUID()) || to.isSpectator() || from.isSpectator() || !from.isAlive()
                || !(stack.getItem() instanceof PlushItem) || stack.getCount()!=1 || !permitted(from,stack)
                || box<0 || note.length()>80 || !note.equals(net.minecraft.util.StringUtil.filterText(note))
                || color<0 || color>3 || Companions.id(stack)==null || !key(stack).equals(expected)
                || !from.getUUID().equals(Companions.holder(stack))
                || !ledger.registry.transferable(from,stack)) return false;
        ledger.registry.observe(stack);
        int inbox=0;
        for(String k:rows.getAllKeys()) if(to.getStringUUID().equals(rows.getCompound(k).getString("to")) && ++inbox>=24) return false;
        var row=new CompoundTag();
        row.putString("state","gift");
        row.putString("owner",from.getStringUUID());
        row.putString("to",to.getStringUUID());
        row.putString("fromName",name(from));
        row.putString("toName",name(to));
        row.putString("note",note);
        row.putInt("color",color);
        row.putLong("day",1+from.getServer().overworld().getDayTime()/24000);
        row.putString("role",Companions.role(stack));
        row.putString("ticket",UUID.randomUUID().toString());
        row.put("parcel",stack.save(from.registryAccess()));
        if(!ledger.journal.begin(expected,"send",from.getUUID(),row.getCompound("parcel"))) return false;
        from.getInventory().getItem(box).shrink(1);
        from.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
        rows.put(expected,row);
        indexTicket(expected,row);
        ledger.journal.commit(expected,from);
        to.displayClientMessage(Component.translatable(Bapp.ID+".album.arrival",name(from)),false);
        return true;
    }
    public boolean handle(Player p,String ticket,String action) {
        if(!p.isAlive() || p.isSpectator() || ticket.length()!=36) return false;
        String id=tickets.get(ticket);
        if(id==null) return false;
        var r=rows.getCompound(id);
        if(!ticket.equals(r.getString("ticket")) || !r.contains("parcel")
                || ledger.safety.blocked(id) || "unknown".equals(r.getString("state"))) return false;
        boolean owner=p.getStringUUID().equals(r.getString("owner"));
        boolean recipient=p.getStringUUID().equals(r.getString("to"));
        if(ledger.returns.contains(id) || ledger.retired(id) || !(owner || recipient)) return false;
        if("gift".equals(r.getString("state")) && !validGift(r)) return false;
        if("decline".equals(action) && recipient && "gift".equals(r.getString("state"))) {
            r.remove("to");
            r.putString("state","declined");
            tickets.remove(ticket);
            r.putString("ticket",UUID.randomUUID().toString());
            indexTicket(id,r);
            ledger.setDirty();
            return true;
        }
        if(!"claim".equals(action)) return false;
        var s=CompanionRecovery.checked(ledger,p,id,r,"parcel");
        if(s.isEmpty() || !SourceWitness.clear(p,id,r,ledger) || CompanionSearch.carried(p,id) || ledger.presence.offline(id)
                || ledger.presence.anchored((ServerLevel)p.level(),Companions.id(s))) return false;
        if(recipient && !"gift".equals(r.getString("state"))) return false;
        if(r.getBoolean("restored")) discardOldCopies(p,id);
        int slot=p.getInventory().getFreeSlot();
        if(slot<0 || !ledger.journal.begin(id,recipient?"accept":"claim",p.getUUID(),r.getCompound("parcel"),
                recipient?Companions.afterTransfer(p,s):null)) return false;
        tickets.remove(ticket);
        rows.remove(id);
        ledger.setDirty();
        if(recipient) {
            var total=ledger.edit(id);
            if(CompanionEvents.history()) {
                var stamp=new CompoundTag();
                for(String k:List.of("day","fromName","toName","color","note","owner","to")) stamp.put(k,r.get(k).copy());
                var history=total.getList("gifts",Tag.TAG_COMPOUND);
                history.add(stamp);
                total.put("gifts",history);
            } else total.putInt("unlistedGifts",total.getInt("unlistedGifts")+1);
            Companions.transfer(p,s);
        }
        p.getInventory().setItem(slot,s);
        ledger.journal.commit(id,p,recipient);
        Companions.acquire(p,s);
        if(recipient) Companions.event(p,s,"gift");
        else if(!r.contains("fromName")) Companions.event(p,s,"returned");
        return true;
    }
    private static boolean validGift(CompoundTag row) {
        for(String key:List.of("owner","to","note","fromName","toName"))
            if(!row.contains(key,Tag.TAG_STRING)) return false;
        return row.contains("color",Tag.TAG_INT) && row.contains("day",Tag.TAG_LONG)
                && !row.getString("to").equals(row.getString("owner"));
    }

    boolean deposit(ItemEntity drop,UUID owner) {
        var s=drop.getItem();
        if(drop.isRemoved() || !ledger.registry.matches(s) || Companions.id(s)==null || owner==null
                || ledger.reserved(key(s)) || Companions.holder(s)!=null && !owner.equals(Companions.holder(s))) return false;
        ledger.registry.observe(s);
        var row=new CompoundTag();
        row.putString("state","safe");
        row.putString("owner",owner.toString());
        row.putString("role",Companions.role(s));
        row.putString("ticket",UUID.randomUUID().toString());
        row.put("parcel",s.save(drop.level().registryAccess()));
        DropTracker.locate(row,drop);
        SourceWitness.mark(row,drop);
        if(!ledger.journal.begin(key(s),"deposit",owner,row.getCompound("parcel"))) return false;
        rows.put(key(s),row);
        indexTicket(key(s),row);
        ledger.journal.commit(key(s),null);
        ledger.journal.source(key(s),drop.getUUID());
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }
    public List<CompoundTag> snapshot(Player p) {
        return page(p,0).rows();
    }
    int messageCount(Player player) {
        int count=ledger.returns.deathCount(player);
        var user=player.getStringUUID();
        for(String id:rows.getAllKeys()) {
            var row=rows.getCompound(id);
            if(user.equals(row.getString("to")) || user.equals(row.getString("owner"))) count++;
        }
        return count;
    }

    HandbookItem.Page page(Player p,int requested) {
        var list=new ArrayList<CompoundTag>();
        for(String id:rows.getAllKeys()) {
            var r=rows.getCompound(id);
            boolean recipient=p.getStringUUID().equals(r.getString("to"));
            if(!recipient && !p.getStringUUID().equals(r.getString("owner"))) continue;
            var view=new CompoundTag();
            for(String k:List.of("role","state","day","note","color","fromName","toName","world","pos","ticket"))
                if(r.contains(k)) view.put(k,r.get(k).copy());
            view.putString("id",id);
            if(!r.contains("parcel") || ledger.safety.blocked(id)) view.remove("ticket");
            if(ledger.safety.blocked(id)) view.putString("state","conflict");
            else if(recipient) view.putString("state","inbox");
            list.add(view);
        }
        ledger.returns.describeDeath(p,list);
        list.sort(Comparator.comparingInt((CompoundTag t)->t.contains("ticket") ? 0 : 1)
                .thenComparing(t->-t.getLong("day")).thenComparing(t->t.getString("id")));
        int index=HandbookItem.index(requested,list.size());
        return new HandbookItem.Page(list.stream().skip(index/128*128).limit(128).toList(),index,list.size());
    }
    boolean salvage(Player player,ItemStack stack) {
        String id=key(stack);
        if(rows.contains(id)) return false;
        var row=new CompoundTag();
        row.putString("state","unknown");
        row.putString("owner",player.getStringUUID());
        row.putString("role",Companions.role(stack));
        row.putString("world",player.level().dimension().location().toString());
        row.putLong("block",player.blockPosition().asLong());
        row.putString("pos",player.blockPosition().toShortString());
        row.putString("entity",id);
        row.put("backup",stack.save(player.registryAccess()));
        if(!CompanionRecovery.restore(ledger,player,id,row)) return false;
        rows.put(id,row);
        indexTicket(id,row);
        ledger.setDirty();
        return true;
    }

    ItemStack stored(Player owner,String id) {
        var row=rows.getCompound(id);
        if(!row.contains("parcel") || !owner.getStringUUID().equals(row.getString("owner"))) return ItemStack.EMPTY;
        return ItemStack.parseOptional(owner.registryAccess(),row.getCompound("parcel"));
    }

    String status(String id) { return rows.getCompound(id).getString("state"); }

    private static void discardOldCopies(Player player,String id) {
        var inventory=player.getInventory();
        for(int slot=0;slot<inventory.getContainerSize();slot++) {
            var stack=inventory.getItem(slot);
            if(id.equals(key(stack))) Companions.discardIfStale(stack,(ServerLevel)player.level());
        }
    }
    public boolean restore(Player p,String id) {
        var entry=rows.getCompound(id);
        if(!CompanionRecovery.restore(ledger,p,id,entry)) return false;
        indexTicket(id,entry);
        return true;
    }
}
