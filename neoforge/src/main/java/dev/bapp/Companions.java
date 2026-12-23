package dev.bapp;

import dev.bapp.core.Bond;
import dev.bapp.core.Memories;
import java.util.*;
import java.time.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** Identity travels with the stack. Bond and memories belong to the player/doll pair. */
public final class Companions {
    private static final String ID=Bapp.ID+":serial", HOLDER=Bapp.ID+":holder", ERASED=Bapp.ID+":erased_for";
    static CompoundTag child(CompoundTag tag,String key) {
        if (!tag.contains(key)) tag.put(key,new CompoundTag());
        return tag.getCompound(key);
    }
    private static UUID read(ItemStack stack,String key) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }
    public static UUID id(ItemStack stack) { return read(stack,ID); }
    static UUID holder(ItemStack stack) { return read(stack,HOLDER); }
    static long generation(ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.contains(GENERATION,net.minecraft.nbt.Tag.TAG_LONG) ? tag.getLong(GENERATION) : 0;
    }
    static boolean current(ItemStack stack,ServerLevel level) {
        UUID serial=id(stack);
        return serial==null || generation(stack)==CompanionLedger.get(level).generation(serial.toString());
    }
    static void setGeneration(ItemStack stack,long generation) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> {
            if(generation==0) tag.remove(GENERATION);
            else tag.putLong(GENERATION,generation);
        });
    }
    static boolean discardIfStale(ItemStack stack,ServerLevel level) {
        if(stack.isEmpty() || current(stack,level)) return false;
        stack.setCount(0);
        return true;
    }
    static boolean dormant(Player p,ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(ERASED) && p.getUUID().equals(tag.getUUID(ERASED));
    }
    public static void reactivate(Player p,ItemStack stack) { CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove(ERASED)); }
    static String role(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }
    private static CompoundTag records(Player p) { return child(Patterns.data(p),"partners"); }
    static boolean registered(Player p,UUID serial) {
        return serial!=null && records(p).contains(serial.toString(),net.minecraft.nbt.Tag.TAG_COMPOUND);
    }
    public static boolean retired(Player p,UUID serial) {
        return serial!=null && ledger(p).retired(serial.toString());
    }
    static void forgetRetiredRecord(Player p,UUID serial) {
        if(serial!=null && retired(p,serial)) records(p).remove(serial.toString());
    }
    static void purgeRetiredRecords(Player p,ServerLevel level) {
        var ledger=CompanionLedger.get(level);
        var all=records(p);
        for(String key:new ArrayList<>(all.getAllKeys())) if(ledger.retired(key)) all.remove(key);
    }
    public static String shortId(UUID id) {
        if(id==null) return "--------";
        long value=id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(),19);
        String alphabet="23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
        char[] out=new char[7];
        for(int i=0;i<out.length;i++) { out[i]=alphabet.charAt((int)(value&31)); value>>>=5; }
        return new String(out);
    }

    /** Only the player's own record. A subsequent pickup or explicit interaction starts fresh. */
    public static boolean erasePersonal(Player p,UUID serial) {
        if(!(p.level() instanceof ServerLevel) || p.isSpectator() || !registered(p,serial)) return false;
        var inventory=p.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++) markErased(p,serial,inventory.getItem(i));
        markErased(p,serial,p.containerMenu.getCarried());
        records(p).remove(serial.toString());
        CompanionEvents.forgetActive(p,serial);
        return true;
    }
    private static void markErased(Player p,UUID serial,ItemStack stack) {
        if(serial.equals(id(stack))) CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putUUID(ERASED,p.getUUID()));
    }

    public static boolean retire(Player actor,UUID serial) {
        if(!(actor.level() instanceof ServerLevel level) || actor.isSpectator() || serial==null) return false;
        var ledger=ledger(actor);
        String id=serial.toString();
        if(ledger.retired(id) || !records(actor).contains(id)) return false;
        ledger.retire(id);
        var onlinePlayers=new LinkedHashSet<Player>(actor.getServer().getPlayerList().getPlayers());
        onlinePlayers.add(actor);
        for(var online:onlinePlayers) {
            var inv=online.getInventory();
            for(int slot=0;slot<inv.getContainerSize();slot++)
                if(serial.equals(Companions.id(inv.getItem(slot)))) inv.setItem(slot,ItemStack.EMPTY);
            if(serial.equals(Companions.id(online.containerMenu.getCarried()))) online.containerMenu.setCarried(ItemStack.EMPTY);
            CompanionEvents.forgetActive(online,serial);
            records(online).remove(id);
        }
        for(var world:actor.getServer().getAllLevels()) {
            for(var entity:world.getAllEntities()) {
                if(entity instanceof net.minecraft.world.entity.item.ItemEntity drop && serial.equals(Companions.id(drop.getItem()))) {
                    drop.setItem(ItemStack.EMPTY); drop.discard();
                }
            }
        }
        ledger.eraseWorldRecord(id);
        ledger.erasePending(id,actor.registryAccess());
        return true;
    }
    private static long day(Player p) { return 1+p.getServer().overworld().getDayTime()/24000; }
    static void transfer(Player p,ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove(HOLDER));
        acquire(p,stack);
    }
    public static void acquire(Player p,ItemStack stack) {
        if (p.level().isClientSide || p.isSpectator() || !(stack.getItem() instanceof PlushItem) || dormant(p,stack)) return;
        if(retired(p,id(stack))) { forgetRetiredRecord(p,id(stack)); return; }
        if(!ServiceDesk.permitted(p,stack)) return;
        UUID serial=id(stack);
        var old=holder(stack);
        if (serial!=null && p.getUUID().equals(old) && records(p).contains(serial.toString())) {
            if(p.tickCount%20==0) ledger(p).desk.acquired(stack);
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->{
            if (!t.hasUUID(ID)) t.putUUID(ID,UUID.randomUUID());
            t.putUUID(HOLDER,p.getUUID());
        });
        String role=role(stack);
        ledger(p).desk.acquired(stack);
        Patterns.collect(p,role);
        var r=record(p,stack);
        if(serial!=null && r.getCompound("memories").contains("met") && !p.getUUID().equals(old))
            remember(p,r,"reunion",10);
        remember(p,r,"met",0);
        int count=(int)Bapp.PLUSHIES.keySet().stream().filter(k->Patterns.collected(p,k)).count();
        for(int n:new int[]{5,15,34}) if(count>=n) award(p,"set"+n);
        if(HeldBuffs.variants().containsKey(role)) remember(p,r,"variant",5);
    }
    static void separate(Player p,ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove(ID));
        acquire(p,stack);
    }
    static void sewn(Player p,ItemStack stack) {
        acquire(p,stack);
        var total=ledger(p).edit(id(stack).toString());
        total.putString("maker",p.getGameProfile().getName());
        total.putString("date",LocalDate.now(ZoneOffset.UTC).toString());
        event(p,stack,"sewn");
    }
    private static CompanionLedger ledger(Player p) { return CompanionLedger.get((ServerLevel)p.level()); }
    private static CompoundTag record(Player p,ItemStack stack) {
        var r=child(records(p),id(stack).toString());
        r.putString("role",role(stack));
        r.putLong("seen",p.level().getGameTime());
        syncName(r,stack);
        return r;
    }
    private static void syncName(CompoundTag r,ItemStack stack) {
        if(stack.has(DataComponents.CUSTOM_NAME)) r.putString("name",stack.getHoverName().getString(48));
        else r.remove("name");
    }
    static void award(Player p,String key) {
        if (!(p instanceof ServerPlayer sp) || sp.connection==null) return;
        var a=sp.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"companions/"+key));
        if (a!=null) sp.getAdvancements().award(a,"event");
    }
    private static void gain(Player p,CompoundTag r,int units) {
        int old=r.getInt("bond"), next=Bond.add(old,units);
        if(old==next) return;
        r.putInt("bond",next);
        int oldLevel=Bond.level(old),newLevel=Bond.level(next);
        if(oldLevel<newLevel && p instanceof ServerPlayer server)
            for(int level=oldLevel+1;level<=newLevel;level++)
                CompanionNotice.send(server,r.getString("role"),level);
        if(next==Bond.MAX) remember(p,r,"close",0);
    }
    /** Test tools use the same level notifications and one-time milestones as natural gains. */
    static int adjustTestBond(Player p,ItemStack stack,int points) {
        if (!BondTester.allowed(p) || !(p.level() instanceof ServerLevel) || p.isSpectator() || stack.getCount()!=1
                || !(stack.getItem() instanceof PlushItem) || !ServiceDesk.permitted(p,stack)) return -1;
        acquire(p,stack);
        if(!p.getUUID().equals(holder(stack)) || !registered(p,id(stack))) return -1;
        var r=record(p,stack);
        gain(p,r,Math.clamp((long)points*Bond.UNIT,-Bond.MAX,Bond.MAX));
        return r.getInt("bond");
    }
    private static void remember(Player p,CompoundTag r,String key,int points) {
        var memories=child(r,"memories");
        if (memories.contains(key)) return;
        memories.putLong(key,day(p));
        award(p,key);
        gain(p,r,points*Bond.UNIT);
    }
    private static void count(CompoundTag r,CompoundTag total,String key) {
        r.putLong(key,r.getLong(key)+1);
        total.putLong(key,total.getLong(key)+1);
    }
    public static void event(Player p,ItemStack stack,String key) {
        if (!(p.level() instanceof ServerLevel) || p.isSpectator() || !(stack.getItem() instanceof PlushItem) || dormant(p,stack)) return;
        acquire(p,stack);
        if(!p.getUUID().equals(holder(stack)) || !registered(p,id(stack))) return;
        var r=record(p,stack);
        if (!key.equals("met")) remember(p,r,"met",0);
        long now=p.level().getGameTime();
        switch(key) {
            case "hug","music" -> {
                String last="last_"+key;
                boolean hug=key.equals("hug");
                if(hug) count(r,ledger(p).edit(id(stack).toString()),key);
                if(r.contains(last) && now-r.getLong(last)<(hug?1200:6000)) return;
                r.putLong(last,now);
                if(!hug) count(r,ledger(p).edit(id(stack).toString()),key);
                gain(p,r,(hug?2:3)*Bond.UNIT);
            }
            case "rescue" -> {
                count(r,ledger(p).edit(id(stack).toString()),key);
                gain(p,r,50*Bond.UNIT);
                if(r.getLong(key)>=5) remember(p,r,"five",20);
                if(r.getCompound("memories").getLong("met")==day(p)) remember(p,r,"same_day",10);
            }
            case "void" -> remember(p,r,"returned",5);
        }
        remember(p,r,key,5);
    }
    public static void second(Player p,ItemStack stack,Bond.Mode mode,double distance) {
        acquire(p,stack);
        if (p.level().isClientSide || !p.getUUID().equals(holder(stack)) || !registered(p,id(stack))
                || p.isSpectator() || !ServiceDesk.permitted(p,stack)) return;
        var r=record(p,stack);
        long now=p.level().getGameTime();
        if(r.contains("second") && now-r.getLong("second")<20) return;
        r.putLong("second",now);
        var total=ledger(p).edit(id(stack).toString());
        count(r,total,"time");
        gain(p,r,mode.units);
        if(mode==Bond.Mode.WORN) remember(p,r,"wear",5);
        long seconds=r.getLong("time");
        for(int h:new int[]{1,10,100}) if(seconds>=h*3600) remember(p,r,"hour"+h,10);
        if(mode==Bond.Mode.NEARBY) return;
        double d=Bond.distance(distance);
        if(d>0) {
            for(var t:List.of(r,total)) t.putDouble("meters",t.getDouble("meters")+d);
            for(int km:new int[]{1,10,100}) if(r.getDouble("meters")>=km*1000) remember(p,r,"km"+km,10);
        }
        var dim=p.level().dimension();
        String name=dim.location().toString();
        child(total,"worlds").putBoolean(name,true);
        var worlds=child(r,"worlds");
        if(!worlds.contains(name)) {
            worlds.putBoolean(name,true);
            if(dim!=Level.OVERWORLD) gain(p,r,30*Bond.UNIT);
        }
        if(dim==Level.NETHER) remember(p,r,"nether",10);
        if(dim==Level.END) remember(p,r,"end",10);
        if(p.isFallFlying()) remember(p,r,"flight",10);
        if(p.isInPowderSnow && role(stack).equals("koyuki-ice")) remember(p,r,"snow",15);
    }
    // Keep new dates outside the visible memory list until localized presentation is approved.
    static void adventure(Player p,ItemStack stack,String key) {
        if(p.isSpectator() || !(p.level() instanceof ServerLevel) || !ServiceDesk.permitted(p,stack)) return;
        acquire(p,stack);
        if(!p.getUUID().equals(holder(stack)) || !registered(p,id(stack))) return;
        var dates=child(records(p).getCompound(id(stack).toString()),"adventures");
        if(!dates.contains(key)) dates.putLong(key,day(p));
    }
    static int level(Player p,ItemStack stack) {
        return Bond.level(records(p).getCompound(String.valueOf(id(stack))).getInt("bond"));
    }
    public static List<CompoundTag> snapshot(Player p) {
        return page(p,0).rows();
    }
    static HandbookItem.Page page(Player p,int requested) {
        return query(p,requested,Query.DEFAULT);
    }
    public enum Order implements net.neoforged.neoforge.common.TranslatableEnum {
        RECENT, BOND, TIME, MET;
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable(Bapp.ID+".album.order."+name().toLowerCase(Locale.ROOT));
        }
    }
    /** Localized names can be resolved to role IDs by the client. Never trust a client-supplied owner. */
    public record Query(String text,Set<String> roles,Order order,boolean carried,boolean sent) {
        public static final Query DEFAULT=new Query("",Set.of(),Order.RECENT,false,false);
        public Query {
            text=text.strip().toLowerCase(Locale.ROOT);
            roles=Set.copyOf(roles);
            Objects.requireNonNull(order);
        }
        private boolean matches(String id,CompoundTag row) {
            boolean shortMatch=false;
            if(!text.isEmpty()) try { shortMatch=shortId(UUID.fromString(id)).toLowerCase(Locale.ROOT).contains(text); }
            catch(IllegalArgumentException ignored) {}
            return text.isEmpty() || id.contains(text) || row.getString("role").contains(text)
                    || shortMatch
                    || roles.contains(row.getString("role")) || row.getString("name").toLowerCase(Locale.ROOT).contains(text);
        }
        private long score(CompoundTag row) {
            return switch(order) {
                case RECENT -> row.getLong("seen");
                case BOND -> row.getInt("bond");
                case TIME -> row.getLong("time");
                case MET -> row.getCompound("memories").getLong("met");
            };
        }
    }
    private static boolean sentBy(CompoundTag total,String owner) {
        var gifts=total.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
        for(int i=0;i<gifts.size();i++) if(owner.equals(gifts.getCompound(i).getString("owner"))) return true;
        return false;
    }
    public static HandbookItem.Page query(Player p,int requested,Query query) {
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
            .filter(k->!query.carried || held.contains(k))
            .filter(k->query.matches(k,all.getCompound(k)))
            .filter(k->!query.sent || sentBy(ledger.view(k),p.getStringUUID()))
            .sorted(Comparator.comparing((String k)->query.order==Order.RECENT && !held.contains(k))
                .thenComparing(Comparator.comparingLong((String k)->query.score(all.getCompound(k))).reversed())
                .thenComparing(k->k)).toList();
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
