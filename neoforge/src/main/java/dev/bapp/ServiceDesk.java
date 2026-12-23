package dev.bapp;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import com.mojang.logging.LogUtils;

/** Only a detached stack may be claimed. Sightings alone never grant an item. */
public final class ServiceDesk {
    private static final String TRACKED_ID=Bapp.ID+":tracked_id";
    private final CompoundTag rows;
    private final CompanionLedger ledger;
    ServiceDesk(CompanionLedger ledger,CompoundTag data) {
        this.ledger=ledger;
        rows=data;
    }
    CompoundTag save() { return rows.copy(); }
    public static ServiceDesk of(Player p) { return CompanionLedger.get((ServerLevel)p.level()).desk; }
    static boolean permitted(Player p,ItemStack stack) {
        if(!(stack.getItem() instanceof PlushItem) || p.level().isClientSide) return true;
        var serial=Companions.id(stack);
        if(serial!=null && p.level() instanceof ServerLevel server && CompanionLedger.get(server).retired(serial.toString())) return false;
        if(!CompanionEvents.BIND.get()) return true;
        var owner=Companions.holder(stack);
        return owner==null || p.getUUID().equals(owner);
    }
    public static void picked(ItemEntityPickupEvent.Post event) {
        if(event.getOriginalStack().getItem() instanceof PlushItem && event.getCurrentStack().isEmpty()
                && event.getPlayer().level() instanceof ServerLevel level) {
            Companions.reactivate(event.getPlayer(),event.getOriginalStack());
            Companions.acquire(event.getPlayer(),event.getOriginalStack());
            CompanionLedger.get(level).desk.acquired(event.getOriginalStack());
        }
    }
    public static void pickup(ItemEntityPickupEvent.Pre e) {
        var stack=e.getItemEntity().getItem();
        if(stack.getItem() instanceof PlushItem && !permitted(e.getPlayer(),stack))
            e.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
    }
    public static void breaking(BlockEvent.BreakEvent e) {
        if(e.getLevel().getBlockEntity(e.getPos()) instanceof PlushEntity plush && !plush.allowed(e.getPlayer()))
            e.setCanceled(true);
    }
    private static String key(ItemStack s) { return String.valueOf(Companions.id(s)); }
    void acquired(ItemStack stack) {
        String id=key(stack);
        if(!rows.contains(id)) return;
        var row=rows.getCompound(id);
        if(!row.contains("parcel") || row.getBoolean("restored")) {
            rows.remove(id);
            ledger.setDirty();
        }
    }
    private static void locate(CompoundTag row,ItemEntity drop) {
        row.putString("world",drop.level().dimension().location().toString());
        row.putString("pos",drop.blockPosition().toShortString());
        row.putLong("day",1+drop.level().getServer().overworld().getDayTime()/24000);
    }
    void watch(ItemEntity drop,ItemStack stack,UUID owner) {
        if(owner==null || Companions.id(stack)==null) return;
        String id=key(stack);
        var row=rows.getCompound(id);
        if(row.getBoolean("restored")) {
            acquired(stack);
            row=new CompoundTag();
        }
        if(row.contains("parcel")) return;
        drop.getPersistentData().putString(TRACKED_ID,id);
        boolean first=!drop.getStringUUID().equals(row.getString("entity"));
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
    static UUID owner(ItemEntity drop) {
        var holder=Companions.holder(drop.getItem());
        if(holder!=null && CompanionEvents.BIND.get()) return holder;
        return drop.getOwner() instanceof Player p ? p.getUUID() : holder;
    }
    public static void expire(net.neoforged.neoforge.event.entity.item.ItemExpireEvent event) {
        var drop=event.getEntity();
        if(event.getExtraLife()>0 || !(drop.level() instanceof ServerLevel level)
                || !(drop.getItem().getItem() instanceof PlushItem)) return;
        var ledger=CompanionLedger.get(level);
        UUID owner=owner(drop);
        if(CompanionEvents.AUTO.get() || Companions.id(drop.getItem())==null)
            ledger.recover(drop,owner,"returned");
        else ledger.desk.deposit(drop,owner);
    }
    public static void leave(EntityLeaveLevelEvent e) {
        if(!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof ItemEntity drop)
                || drop.getRemovalReason()==null
                || !drop.getRemovalReason().shouldDestroy()) return;
        // Hoppers and some pipes empty the entity before discarding it. Only clear
        // the sighting for that exact entity, never an escrowed parcel or a later drop.
        if(drop.getItem().isEmpty()) {
            String id=drop.getPersistentData().getString(TRACKED_ID);
            if(id.isEmpty()) return;
            var ledger=CompanionLedger.get(level);
            var sighting=ledger.desk.rows.getCompound(id);
            if(!sighting.contains("parcel") && drop.getStringUUID().equals(sighting.getString("entity"))) {
                ledger.desk.rows.remove(id);
                ledger.setDirty();
            }
            return;
        }
        if(!(drop.getItem().getItem() instanceof PlushItem)) return;
        var desk=CompanionLedger.get(level).desk;
        var row=desk.rows.getCompound(key(drop.getItem()));
        if(!drop.getStringUUID().equals(row.getString("entity")) || row.contains("parcel")) return;
        row.putString("state","unknown");
        locate(row,drop);
        desk.ledger.setDirty();
    }
    static String name(Player p) { return p.getGameProfile().getName(); }
    private boolean occupied(String id) { return rows.getCompound(id).contains("parcel"); }
    boolean occupiedForRetirement(String id) { return occupied(id); }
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
                || occupied(expected) || !from.getUUID().equals(Companions.holder(stack))) return false;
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
        from.getInventory().getItem(box).shrink(1);
        from.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
        rows.put(expected,row);
        ledger.setDirty();
        to.displayClientMessage(Component.translatable(Bapp.ID+".album.arrival",name(from)),false);
        return true;
    }
    public boolean handle(Player p,String ticket,String action) {
        if(!p.isAlive() || p.isSpectator() || ticket.length()!=36) return false;
        for(String id:rows.getAllKeys()) {
            var r=rows.getCompound(id);
            if(!ticket.equals(r.getString("ticket")) || !r.contains("parcel")) continue;
            boolean owner=p.getStringUUID().equals(r.getString("owner"));
            boolean recipient=p.getStringUUID().equals(r.getString("to"));
            if("decline".equals(action) && recipient) {
                r.remove("to");
                r.putString("state","declined");
                r.putString("ticket",UUID.randomUUID().toString());
                ledger.setDirty();
                return true;
            }
            if(!("claim".equals(action) && (owner || recipient))) return false;
            if(r.getBoolean("restored") && inInventory(p,id)) {
                rows.remove(id);
                ledger.setDirty();
                return false;
            }
            int slot=p.getInventory().getFreeSlot();
            if(slot<0) return false;
            var s=ItemStack.parseOptional(p.registryAccess(),r.getCompound("parcel"));
            if(!(s.getItem() instanceof PlushItem) || !id.equals(key(s))) return false;
            rows.remove(id);
            ledger.setDirty();
            if(recipient) {
                var stamp=new CompoundTag();
                for(String k:List.of("day","fromName","toName","color","note","owner","to")) stamp.put(k,r.get(k).copy());
                var total=ledger.edit(id);
                var history=total.getList("gifts",Tag.TAG_COMPOUND);
                history.add(stamp);
                total.put("gifts",history);
                Companions.transfer(p,s);
            }
            p.getInventory().setItem(slot,s);
            Companions.acquire(p,s);
            if(recipient) Companions.event(p,s,"gift");
            else if(!r.contains("fromName")) Companions.event(p,s,"returned");
            return true;
        }
        return false;
    }
    boolean deposit(ItemEntity drop,UUID owner) {
        var s=drop.getItem();
        if(drop.isRemoved() || !(s.getItem() instanceof PlushItem) || Companions.id(s)==null ||
                owner==null || occupied(key(s))) return false;
        var row=new CompoundTag();
        row.putString("state","safe");
        row.putString("owner",owner.toString());
        row.putString("role",Companions.role(s));
        row.putString("ticket",UUID.randomUUID().toString());
        row.put("parcel",s.save(drop.level().registryAccess()));
        locate(row,drop);
        rows.put(key(s),row);
        ledger.setDirty();
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }
    public List<CompoundTag> snapshot(Player p) {
        return page(p,0).rows();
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
            if(recipient) view.putString("state","inbox");
            list.add(view);
        }
        list.sort(Comparator.comparingInt((CompoundTag t)->t.contains("ticket") ? 0 : 1)
                .thenComparing(t->-t.getLong("day")).thenComparing(t->t.getString("id")));
        int index=HandbookItem.index(requested,list.size());
        return new HandbookItem.Page(list.stream().skip(index/128*128).limit(128).toList(),index,list.size());
    }
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bapp").requires(s->s.hasPermission(3))
            .then(Commands.literal("restore").then(Commands.argument("player",EntityArgument.player())
            .then(Commands.argument("serial",UuidArgument.uuid()).then(Commands.literal("confirm").executes(c->{
                var p=EntityArgument.getPlayer(c,"player");
                String id=UuidArgument.getUuid(c,"serial").toString();
                boolean ok=of(p).restore(p,id);
                LogUtils.getLogger().info("BAPP restore by {} for {} serial {} success={}",c.getSource().getTextName(),p.getUUID(),id,ok);
                if(ok) c.getSource().sendSuccess(()->Component.literal("BAPP + "+id),true);
                else c.getSource().sendFailure(Component.literal("BAPP × "+id));
                return ok ? 1 : 0;
            }))))));
    }
    private static boolean inInventory(Player p,String id) {
        if(hasStack(p,id)) return true;
        for(var online:p.getServer().getPlayerList().getPlayers())
            if(online!=p && hasStack(online,id)) return true;
        return false;
    }
    private static boolean hasStack(Player p,String id) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) if(id.equals(key(inv.getItem(i)))) return true;
        return id.equals(key(p.containerMenu.getCarried()));
    }
    public boolean restore(Player p,String id) {
        var r=rows.getCompound(id);
        if(!"unknown".equals(r.getString("state")) || !p.getStringUUID().equals(r.getString("owner"))
                || !r.contains("backup") || occupied(id)) return false;
        if(inInventory(p,id)) return false;
        for(var level:p.getServer().getAllLevels()) {
            if(level.getEntity(UUID.fromString(r.getString("entity")))!=null) return false;
        }
        r.putBoolean("restored",true);
        r.put("parcel",r.get("backup"));
        r.remove("backup");
        r.putString("ticket",UUID.randomUUID().toString());
        r.putString("state","safe");
        ledger.setDirty();
        return true;
    }
}
