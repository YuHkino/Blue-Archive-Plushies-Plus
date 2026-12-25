package dev.bapp;

import dev.bapp.core.Bond;
import static dev.bapp.CompanionProgress.remember;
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

/** Identity travels with the stack. Bond and memories belong to the player/doll pair. */
public final class Companions {
    private static final String ID=Bapp.ID+":serial", HOLDER=Bapp.ID+":holder", ERASED=Bapp.ID+":erased_for",
            GENERATION=Bapp.ID+":generation", CHIEF=Bapp.ID+":chief", STAR=Bapp.ID+":star";
    static CompoundTag child(CompoundTag tag,String key) {
        if (!tag.contains(key)) tag.put(key,new CompoundTag());
        return tag.getCompound(key);
    }
    private static UUID read(ItemStack stack,String key) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }
    public static UUID id(ItemStack stack) { return read(stack,ID); }
    public static boolean contains(ItemStack stack,UUID serial,long generation) {
        return !CompanionSearch.visit(stack,item->item.getItem() instanceof PlushItem
                && serial.equals(id(item)) && generation(item)==generation).isEmpty();
    }
    private static final String CUSTODIAN=Bapp.ID+":custodian";
    static UUID custodian(ItemStack stack) { return read(stack,CUSTODIAN); }
    static void carriedBy(Player player,ItemStack stack) {
        if(stack.getCount()!=1 || !(stack.getItem() instanceof PlushItem) || id(stack)==null || holder(stack)!=null
                || player.getUUID().equals(custodian(stack))) return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putUUID(CUSTODIAN,player.getUUID()));
    }
    static UUID holder(ItemStack stack) { return read(stack,HOLDER); }
    static long generation(ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.contains(GENERATION,net.minecraft.nbt.Tag.TAG_LONG) ? tag.getLong(GENERATION) : 0;
    }
    static boolean current(ItemStack stack,ServerLevel level) {
        UUID serial=id(stack);
        if(serial==null) return true;
        var ledger=CompanionLedger.get(level);
        return !ledger.retired(serial.toString()) && generation(stack)==ledger.generation(serial.toString());
    }
    static void setGeneration(ItemStack stack,long generation) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> {
            if(generation==0) tag.remove(GENERATION);
            else tag.putLong(GENERATION,generation);
        });
    }
    static boolean discardIfStale(ItemStack stack,ServerLevel level) {
        if(stack.isEmpty() || !CompanionLedger.get(level).safety.obsolete(stack)) return false;
        stack.setCount(0);
        return true;
    }
    static boolean dormant(Player p,ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(ERASED) && p.getUUID().equals(tag.getUUID(ERASED));
    }
    public static void reactivate(Player p,ItemStack stack) {
        if(dormant(p,stack)) CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove(ERASED));
    }
    static String role(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }
    static CompoundTag records(Player p) { return child(Patterns.data(p),"partners"); }
    static boolean registered(Player p,UUID serial) {
        return serial!=null && records(p).contains(serial.toString(),net.minecraft.nbt.Tag.TAG_COMPOUND);
    }
    /** Legacy storage accessor kept so older saves can be migrated without losing a favorite. */
    private static UUID legacyChief(Player p) {
        var tag=Patterns.data(p);
        return tag.hasUUID(CHIEF) ? tag.getUUID(CHIEF) : null;
    }
    /** Compatibility alias for older callers. Chief is now the first starred companion. */
    static boolean chief(Player p,UUID serial) { return starred(p,serial); }
    static boolean starred(Player p,UUID serial) {
        if(serial==null || !registered(p,serial)) return false;
        var row=records(p).getCompound(serial.toString());
        if(serial.equals(legacyChief(p))) {
            row.putBoolean(STAR,true);
            Patterns.data(p).remove(CHIEF);
        }
        return row.getBoolean(STAR);
    }
    static boolean toggleStar(Player p,UUID serial) {
        if(!(p.level() instanceof ServerLevel) || !registered(p,serial) || retired(p,serial)) return false;
        var row=records(p).getCompound(serial.toString());
        boolean active=!starred(p,serial);
        row.putBoolean(STAR,active);
        return row.getBoolean(STAR);
    }
    /** Compatibility alias. The old single chief slot now toggles the same star flag. */
    static boolean toggleChief(Player p,UUID serial) {
        return toggleStar(p,serial);
    }
    static String chiefRole(Player p) {
        return records(p).getAllKeys().stream()
                .filter(k -> {
                    try { return starred(p,UUID.fromString(k)); }
                    catch(IllegalArgumentException ignored) { return false; }
                })
                .findFirst()
                .map(k -> records(p).getCompound(k).getString("role"))
                .orElse("");
    }
    private static void clearChiefIf(Player p,UUID serial) {
        if(serial!=null && serial.equals(legacyChief(p))) Patterns.data(p).remove(CHIEF);
    }
    public static boolean retired(Player p,UUID serial) {
        if(serial==null || !(p.level() instanceof ServerLevel level)) return false;
        return CompanionLedger.get(level).retired(serial.toString());
    }
    static void forgetRetiredRecord(Player p,UUID serial) {
        if(serial!=null && retired(p,serial)) {
            records(p).remove(serial.toString());
            clearChiefIf(p,serial);
        }
    }
    static void purgeRetiredRecords(Player p,ServerLevel level) {
        var ledger=CompanionLedger.get(level);
        var all=records(p);
        for(String key:new ArrayList<>(all.getAllKeys())) if(ledger.retired(key)) {
            all.remove(key);
            try { clearChiefIf(p,UUID.fromString(key)); } catch(IllegalArgumentException ignored) {}
        }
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
        clearChiefIf(p,serial);
        return true;
    }
    private static void markErased(Player p,UUID serial,ItemStack stack) {
        if(serial.equals(id(stack))) CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putUUID(ERASED,p.getUUID()));
    }

    public static boolean retire(Player actor,UUID serial) {
        if(!(actor.level() instanceof ServerLevel level) || actor.isSpectator() || serial==null) return false;
        var ledger=ledger(actor);
        String id=serial.toString();
        if(!CompanionRegistry.canRetire(actor,serial)) return false;
        if(!ledger.journal.begin(id,"retire",actor.getUUID(),new CompoundTag())) return false;
        ledger.retire(id);
        var onlinePlayers=new LinkedHashSet<Player>(actor.getServer().getPlayerList().getPlayers());
        onlinePlayers.add(actor);
        for(var online:onlinePlayers) {
            var inv=online.getInventory();
            for(int slot=0;slot<inv.getContainerSize();slot++)
                if(serial.equals(Companions.id(inv.getItem(slot)))) inv.setItem(slot,ItemStack.EMPTY);
            var ender=online.getEnderChestInventory();
            for(int slot=0;slot<ender.getContainerSize();slot++)
                if(serial.equals(id(ender.getItem(slot)))) ender.setItem(slot,ItemStack.EMPTY);
            if(serial.equals(Companions.id(online.containerMenu.getCarried()))) online.containerMenu.setCarried(ItemStack.EMPTY);
            CompanionEvents.forgetActive(online,serial);
            records(online).remove(id);
            clearChiefIf(online,serial);
        }
        // Only touch indexed loaded entities. Unloaded copies are invalidated on their next normal check.
        ledger.presence.invalidateFrame(level,serial);
        ledger.desk.drops.invalidate(level,serial);
        ledger.eraseWorldRecord(id);
        ledger.journal.commit(id,actor);
        return true;
    }
    static long day(Player p) { return 1+p.getServer().overworld().getDayTime()/24000; }
    /** Only after desk validation: a formal gift also transfers a bound companion. */
    static void transfer(Player p,ItemStack stack) {
        var old=holder(stack);
        assignHolder(p,stack);
        ledger(p).registry.assign(stack);
        registerPersonal(p,stack,id(stack),old);
    }
    private static void assignHolder(Player p,ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->{
            t.remove(CUSTODIAN);
            t.putUUID(HOLDER,p.getUUID());
        });
        reactivate(p,stack);
    }
    static CompoundTag afterTransfer(Player player,ItemStack original) {
        var copy=original.copy();
        assignHolder(player,copy);
        return (CompoundTag)copy.save(player.registryAccess());
    }
    /** Explicit enrollment, including re-enrollment after erasing a personal profile. */
    public static boolean adopt(Player p,ItemStack stack) {
        if (!(p.level() instanceof ServerLevel) || !p.isAlive() || p.isSpectator()
                || !(stack.getItem() instanceof PlushItem) || !ServiceDesk.permitted(p,stack)) return false;
        if(stack.getCount()!=1 || !CompanionEvents.registrationAllowed() && holder(stack)==null) return false;
        if(id(stack)==null) {
            // No prior custody can exist for a freshly minted identity.
            if(!ensureSerial(p,stack)) return false;
            transfer(p,stack);
            return true;
        }
        UUID serial=id(stack);
        if(p.getUUID().equals(holder(stack)) && registered(p,serial)) return false;
        if(!ledger(p).registry.transferable(p,stack)) return false;
        // First registration leaves the only physical item in place; no custody hand-off to journal.
        if(holder(stack)==null || p.getUUID().equals(holder(stack))) {
            transfer(p,stack);
            return true;
        }
        var journal=ledger(p).journal;
        if(!journal.begin(serial.toString(),"adopt",p.getUUID(),(CompoundTag)stack.save(p.registryAccess()),afterTransfer(p,stack))) return false;
        transfer(p,stack);
        journal.commit(serial.toString(),p);
        return true;
    }
    /** Only explicit registration or a legacy migration may mint a serial. */
    static boolean ensureSerial(Player p,ItemStack stack) {
        if(p.level().isClientSide || p.isSpectator() || !(stack.getItem() instanceof PlushItem)
                || stack.getCount()!=1 || id(stack)!=null || DollKind.of(stack)==DollKind.UNRESOLVED) return false;
        DollKind.protect(stack);
        UUID serial=UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putUUID(ID,serial));
        setGeneration(stack,0);
        return true;
    }
    /** Maintain data for an already adopted plush. Merely carrying an unowned item never adopts it. */
    public static void acquire(Player p,ItemStack stack) {
        if (p.level().isClientSide || p.isSpectator() || !(stack.getItem() instanceof PlushItem) || dormant(p,stack)) return;
        UUID serial=id(stack), owner=holder(stack);
        if(retired(p,serial)) { forgetRetiredRecord(p,serial); return; }
        if(serial==null || owner==null || !p.getUUID().equals(owner) || !ServiceDesk.permitted(p,stack)) return;
        ledger(p).registry.observe(stack);
        if(records(p).contains(serial.toString())) return;
        registerPersonal(p,stack,serial,owner);
    }
    private static void registerPersonal(Player p,ItemStack stack,UUID serial,UUID old) {
        String role=role(stack);
        ledger(p).desk.acquired(stack);
        collected(p,role);
        var r=record(p,stack);
        if(serial!=null && r.getCompound("memories").contains("met") && !p.getUUID().equals(old))
            remember(p,r,"reunion",10);
        remember(p,r,"met",0);
        if(HeldBuffs.variants().containsKey(role)) remember(p,r,"variant",5);
    }
    static void collected(Player p,String role) {
        if(Patterns.collected(p,role)) return;
        Patterns.collect(p,role);
        int count=(int)RoleLifecycle.designs().stream().filter(k->Patterns.collected(p,k)).count();
        for(int n:new int[]{5,15,34}) if(count>=n) award(p,"set"+n);
    }
    static void separate(Player p,ItemStack stack) {
        if(!(p.level() instanceof ServerLevel) || !ledger(p).registry.live(stack)) return;
        boolean enrolled=p.getUUID().equals(holder(stack)) && registered(p,id(stack))
                && !dormant(p,stack) && ledger(p).registry.matches(stack);
        UUID serial=UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->{
            t.putUUID(ID,serial);
            t.remove(GENERATION);
            t.remove(ERASED);
            t.remove(CUSTODIAN);
            if(!enrolled) t.remove(HOLDER);
        });
        if(enrolled) {
            ledger(p).registry.assign(stack);
            registerPersonal(p,stack,serial,p.getUUID());
        }
    }
    /** A freshly sewn doll belongs to its maker and starts a personal record immediately. */
    static void sewn(Player p,ItemStack stack) {
        if(stack.getCount()!=1 || DollKind.of(stack)==DollKind.UNRESOLVED) throw new IllegalArgumentException("Invalid sewing output");
        DollKind.protect(stack);
        UUID serial=id(stack);
        if(serial==null) {
            serial=UUID.randomUUID();
            UUID assigned=serial;
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putUUID(ID,assigned));
            setGeneration(stack,0);
        }
        var total=ledger(p).edit(serial.toString());
        total.putString("maker",p.getGameProfile().getName());
        total.putString("date",LocalDate.now(ZoneOffset.UTC).toString());
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> t.putUUID(HOLDER,p.getUUID()));
        ledger(p).registry.assign(stack);
        registerPersonal(p,stack,serial,p.getUUID());
        award(p,"sewn");
    }
    static CompanionLedger ledger(Player p) { return CompanionLedger.get((ServerLevel)p.level()); }
    static CompoundTag record(Player p,ItemStack stack) {
        var r=child(records(p),id(stack).toString());
        r.putString("role",role(stack));
        r.putLong("seen",p.level().getGameTime());
        syncName(r,stack);
        return r;
    }
    static void syncName(CompoundTag r,ItemStack stack) {
        if(stack.has(DataComponents.CUSTOM_NAME)) r.putString("name",stack.getHoverName().getString(48));
        else r.remove("name");
    }
    static void award(Player p,String key) {
        if (!(p instanceof ServerPlayer sp) || sp.connection==null) return;
        var a=sp.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"companions/"+key));
        if (a!=null) sp.getAdvancements().award(a,"event");
    }
    static int adjustTestBond(Player p,ItemStack stack,int points) {
        return CompanionProgress.adjustTestBond(p,stack,points);
    }
    public static void event(Player p,ItemStack stack,String key) {
        CompanionProgress.event(p,stack,key);
    }
    public static void second(Player p,ItemStack stack,Bond.Mode mode,double distance) {
        CompanionProgress.second(p,stack,mode,distance);
    }
    static void adventure(Player p,ItemStack stack,String key) {
        CompanionProgress.adventure(p,stack,key);
    }
    static int level(Player p,ItemStack stack) {
        return CompanionProgress.level(p,stack);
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
        boolean matches(String id,CompoundTag row) {
            boolean shortMatch=false;
            if(!text.isEmpty()) try { shortMatch=shortId(UUID.fromString(id)).toLowerCase(Locale.ROOT).contains(text); }
            catch(IllegalArgumentException ignored) {}
            return text.isEmpty() || id.contains(text) || row.getString("role").contains(text)
                    || shortMatch
                    || roles.contains(row.getString("role")) || row.getString("name").toLowerCase(Locale.ROOT).contains(text);
        }
        long score(CompoundTag row) {
            return switch(order) {
                case RECENT -> row.getLong("seen");
                case BOND -> row.getInt("bond");
                case TIME -> row.getLong("time");
                case MET -> row.getCompound("memories").getLong("met");
            };
        }
    }
    public static HandbookItem.Page query(Player p,int requested,Query query) {
        return CompanionProfiles.query(p,requested,query);
    }
}
