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
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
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
        if(p.level() instanceof ServerLevel server && !Companions.current(stack,server)) return false;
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
                if(hasNearbyCurrentCopy(level,id,drop.blockPosition())) {
                    ledger.desk.rows.remove(id);
                } else if(sighting.contains("backup") && !sighting.getString("owner").isEmpty()) {
                    sighting.putString("state","unknown");
                    if(!sighting.contains("ticket")) sighting.putString("ticket",UUID.randomUUID().toString());
                    locate(sighting,drop);
                } else ledger.desk.rows.remove(id);
                ledger.setDirty();
            }
            return;
        }
        if(!(drop.getItem().getItem() instanceof PlushItem) || Companions.id(drop.getItem())==null) return;
        var desk=CompanionLedger.get(level).desk;
        var row=desk.rows.getCompound(key(drop.getItem()));
        if(row.contains("parcel")) return;
        if(!row.getString("entity").isEmpty() && !drop.getStringUUID().equals(row.getString("entity"))) return;
        if(row.getString("entity").isEmpty()) {
            UUID owner=owner(drop);
            if(owner==null) return;
            row.putString("entity",drop.getStringUUID());
            row.putString("owner",owner.toString());
            row.putString("role",Companions.role(drop.getItem()));
        }
        row.putString("state","unknown");
        row.put("backup",drop.getItem().save(level.registryAccess()));
        if(!row.contains("ticket")) row.putString("ticket",UUID.randomUUID().toString());
        locate(row,drop);
        desk.rows.put(key(drop.getItem()),row);
        desk.ledger.setDirty();
    }
    private static boolean hasNearbyCurrentCopy(ServerLevel level,String id,BlockPos center) {
        for(var player:level.getServer().getPlayerList().getPlayers()) {
            var inventory=player.getInventory();
            for(int slot=0;slot<inventory.getContainerSize();slot++) {
                var stack=inventory.getItem(slot);
                if(id.equals(key(stack)) && Companions.current(stack,level)) return true;
            }
            var carried=player.containerMenu.getCarried();
            if(id.equals(key(carried)) && Companions.current(carried,level)) return true;
        }
        for(BlockPos pos:BlockPos.betweenClosed(center.offset(-2,-2,-2),center.offset(2,2,2))) {
            if(!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof Container container)) continue;
            for(int slot=0;slot<container.getContainerSize();slot++) {
                var stack=container.getItem(slot);
                if(id.equals(key(stack)) && Companions.current(stack,level)) return true;
            }
        }
        return false;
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
            boolean recoveryCandidate="claim".equals(action) && "unknown".equals(r.getString("state"))
                    && r.contains("backup");
            if(!ticket.equals(r.getString("ticket")) || !r.contains("parcel") && !recoveryCandidate) continue;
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
            if("claim".equals(action) && "unknown".equals(r.getString("state"))) {
                if(!owner || !restore(p,id)) return false;
                r=rows.getCompound(id);
            }
            if(r.getBoolean("restored") && inInventory(p,id)) {
                rows.remove(id);
                ledger.setDirty();
                return false;
            }
            int slot=p.getInventory().getFreeSlot();
            if(slot<0) return false;
            var s=ItemStack.parseOptional(p.registryAccess(),r.getCompound("parcel"));
            if(!(s.getItem() instanceof PlushItem) || !id.equals(key(s))
                    || p.level() instanceof ServerLevel level && !Companions.current(s,level)) return false;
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
            if("unknown".equals(r.getString("state")) && r.contains("backup") && !r.contains("ticket")) {
                r.putString("ticket",UUID.randomUUID().toString());
                ledger.setDirty();
            }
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
        if(hasCurrentStack(p,id)) return true;
        for(var online:p.getServer().getPlayerList().getPlayers())
            if(online!=p && hasCurrentStack(online,id)) return true;
        return false;
    }
    private static boolean hasCurrentStack(Player p,String id) {
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(!id.equals(key(stack))) continue;
            if(Companions.discardIfStale(stack,(ServerLevel)p.level())) continue;
            return true;
        }
        var carried=p.containerMenu.getCarried();
        return id.equals(key(carried)) && !Companions.discardIfStale(carried,(ServerLevel)p.level());
    }
    public boolean restore(Player p,String id) {
        var r=rows.getCompound(id);
        if(!"unknown".equals(r.getString("state")) || !p.getStringUUID().equals(r.getString("owner"))
                || !r.contains("backup") || occupied(id)) return false;
        if(inInventory(p,id)) return false;
        for(var level:p.getServer().getAllLevels()) {
            var entity=level.getEntity(UUID.fromString(r.getString("entity")));
            if(entity instanceof ItemEntity drop && id.equals(key(drop.getItem()))
                    && Companions.current(drop.getItem(),level)) return false;
        }
        var restored=ItemStack.parseOptional(p.registryAccess(),r.getCompound("backup"));
        if(!(restored.getItem() instanceof PlushItem) || !id.equals(key(restored))) return false;
        long next=ledger.nextGeneration(id,Companions.generation(restored));
        if(next<0) return false;
        Companions.setGeneration(restored,next);
        r.putBoolean("restored",true);
        r.put("parcel",restored.save(p.registryAccess()));
        r.remove("backup");
        if(!r.contains("ticket")) r.putString("ticket",UUID.randomUUID().toString());
        r.putString("state","safe");
        ledger.setDirty();
        return true;
    }
}
