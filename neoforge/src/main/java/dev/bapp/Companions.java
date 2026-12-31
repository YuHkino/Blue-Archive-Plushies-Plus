package dev.bapp;

import static dev.bapp.CompanionProgress.remember;

import dev.bapp.core.Bond;
import java.time.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Identity travels with the stack. Bond and memories belong to the player/doll pair. */
public final class Companions {
    private static final String ID = CompanionIdentity.SERIAL,
            HOLDER = CompanionIdentity.HOLDER,
            ERASED = Bapp.ID + ":erased_for",
            STAR = Bapp.ID + ":star";

    static CompoundTag child(CompoundTag tag, String key) {
        if (!tag.contains(key)) {
            tag.put(key, new CompoundTag());
        }
        return tag.getCompound(key);
    }

    public static UUID id(ItemStack stack) {
        return CompanionIdentity.read(stack, ID);
    }

    public static boolean contains(ItemStack stack, UUID serial) {
        return !CompanionSearch.visit(
                        stack,
                        item -> item.getItem() instanceof PlushItem && serial.equals(id(item)))
                .isEmpty();
    }

    static UUID holder(ItemStack stack) {
        return CompanionIdentity.read(stack, HOLDER);
    }

    static boolean dormant(Player p, ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(ERASED) && p.getUUID().equals(tag.getUUID(ERASED));
    }

    public static void reactivate(Player p, ItemStack stack) {
        if (dormant(p, stack)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(ERASED));
        }
    }

    static String role(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    static CompoundTag records(Player p) {
        return child(Patterns.data(p), "partners");
    }

    static boolean registered(Player p, UUID serial) {
        return serial != null && records(p).contains(serial.toString(), Tag.TAG_COMPOUND);
    }

    static boolean starred(Player p, UUID serial) {
        if (serial == null || !registered(p, serial)) {
            return false;
        }
        var row = records(p).getCompound(serial.toString());
        return starred(row);
    }

    static boolean starred(CompoundTag row) {
        return row.getBoolean(STAR);
    }

    static boolean toggleStar(Player p, UUID serial) {
        if (!(p.level() instanceof ServerLevel)
                || !registered(p, serial)
                || !ledger(p).registry.active(serial.toString())) {
            return false;
        }
        var row = records(p).getCompound(serial.toString());
        boolean active = !starred(p, serial);
        row.putBoolean(STAR, active);
        CompanionProfiles.changed(p);
        return row.getBoolean(STAR);
    }

    public static String shortId(UUID id) {
        return CompanionIdentity.shortId(id);
    }

    /** Only the player's own record. A subsequent pickup or explicit interaction starts fresh. */
    public static boolean erasePersonal(Player p, UUID serial) {
        if (!(p.level() instanceof ServerLevel) || p.isSpectator() || !registered(p, serial)) {
            return false;
        }
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            markErased(p, serial, inventory.getItem(i));
        }
        markErased(p, serial, p.containerMenu.getCarried());
        records(p).remove(serial.toString());
        CompanionEvents.forgetActive(p, serial);
        return true;
    }

    private static void markErased(Player p, UUID serial, ItemStack stack) {
        if (serial.equals(id(stack))) {
            CustomData.update(
                    DataComponents.CUSTOM_DATA, stack, t -> t.putUUID(ERASED, p.getUUID()));
        }
    }

    static boolean releasable(Player actor, UUID serial) {
        if (!CompanionRegistry.manages(actor, serial)) {
            return false;
        }
        var stack = actor.getOffhandItem();
        return serial.equals(id(stack))
                && !Rescue.charged(stack)
                && HeldBuffs.locked(stack)
                && ledger(actor).registry.transferable(actor, stack);
    }

    public static boolean release(Player actor, UUID serial) {
        if (!releasable(actor, serial)) {
            return false;
        }
        var ledger = ledger(actor);
        var plain = actor.getOffhandItem().copy();
        resetIdentity(plain);
        if (!DollKind.standard(plain)) {
            return false;
        }
        String id = serial.toString();
        // Local conversion only: no custody hand-off, parcel or permanent release receipt.
        actor.setItemInHand(InteractionHand.OFF_HAND, plain);
        records(actor).remove(id);
        CompanionEvents.forgetActive(actor, serial);
        CompanionProfiles.changed(actor);
        ledger.eraseWorldRecord(id);
        return true;
    }

    private static void resetIdentity(ItemStack stack) {
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> {
                    for (String key :
                            List.of(
                                    ID,
                                    HOLDER,
                                    ERASED,
                                    Bapp.ID + ":maker",
                                    Bapp.ID + ":made",
                                    Bapp.ID + ":charged")) {
                        t.remove(key);
                    }
                    t.putString(Bapp.ID + ":ability", "locked");
                    t.putBoolean(Bapp.ID + ":plain", true);
                });
        stack.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
        stack.remove(DataComponents.FIRE_RESISTANT);
    }

    static long day(Player p) {
        return 1 + p.getServer().overworld().getDayTime() / 24000;
    }

    /** Only after desk validation: a formal gift also transfers a bound companion. */
    static void transfer(Player p, ItemStack stack) {
        var old = holder(stack);
        assignHolder(p, stack);
        ledger(p).registry.assign(stack);
        registerPersonal(p, stack, id(stack), old);
    }

    private static void assignHolder(Player p, ItemStack stack) {
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> {
                    t.putUUID(HOLDER, p.getUUID());
                });
        reactivate(p, stack);
    }

    /** Explicit enrollment, including re-enrollment after erasing a personal profile. */
    public static boolean adopt(Player p, ItemStack stack) {
        if (!(p.level() instanceof ServerLevel)
                || !p.isAlive()
                || p.isSpectator()
                || !(stack.getItem() instanceof PlushItem)
                || !ServiceDesk.permitted(p, stack)) {
            return false;
        }
        if (stack.getCount() != 1
                || !CompanionEvents.registrationAllowed() && holder(stack) == null) {
            return false;
        }
        if (id(stack) == null) {
            // No prior custody can exist for a freshly minted identity.
            mint(stack);
            transfer(p, stack);
            return true;
        }
        UUID serial = id(stack);
        if (p.getUUID().equals(holder(stack)) && registered(p, serial)) {
            return false;
        }
        if (!ledger(p).registry.transferable(p, stack)) {
            return false;
        }
        // Personal re-enrollment leaves the only physical item in place; no custody hand-off to
        // journal.
        if (p.getUUID().equals(holder(stack))) {
            reactivate(p, stack);
            registerPersonal(p, stack, serial, p.getUUID());
            return true;
        }
        var journal = ledger(p).journal;
        if (!journal.begin(serial.toString(), "adopt", p.getUUID())) {
            return false;
        }
        transfer(p, stack);
        journal.commit(serial.toString(), p);
        return true;
    }

    private static void mint(ItemStack stack) {
        if (stack.getCount() != 1 || !DollKind.standard(stack)) {
            throw new IllegalArgumentException("Invalid registration input");
        }
        DollKind.protect(stack);
        UUID serial = UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putUUID(ID, serial));
    }

    /**
     * Maintain data for an already adopted plush. Merely carrying an unowned item never adopts it.
     */
    public static void acquire(Player p, ItemStack stack) {
        if (p.level().isClientSide
                || p.isSpectator()
                || !(stack.getItem() instanceof PlushItem)
                || dormant(p, stack)) {
            return;
        }
        UUID serial = id(stack), owner = holder(stack);
        if (serial == null
                || owner == null
                || !p.getUUID().equals(owner)
                || !ServiceDesk.permitted(p, stack)) {
            return;
        }
        if (records(p).contains(serial.toString())) {
            return;
        }
        registerPersonal(p, stack, serial, owner);
    }

    private static void registerPersonal(Player p, ItemStack stack, UUID serial, UUID old) {
        String role = role(stack);
        ledger(p).desk.acquired(stack);
        collected(p, role);
        var r = record(p, stack);
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        String maker = data.getString(Bapp.ID + ":maker"), made = data.getString(Bapp.ID + ":made");
        if (!maker.isBlank()
                && maker.length() <= 48
                && made.length() == 10
                && !ledger(p).view(serial.toString()).contains("maker")) {
            var summary = ledger(p).edit(serial.toString());
            summary.putString("maker", maker);
            summary.putString("date", made);
        }
        if (serial != null
                && r.getCompound("memories").contains("met")
                && !p.getUUID().equals(old)) {
            remember(p, r, "reunion", 10);
        }
        remember(p, r, "met", 0);
        if (HeldBuffs.variants().containsKey(role)) {
            remember(p, r, "variant", 5);
        }
    }

    static void collected(Player p, String role) {
        if (Patterns.collected(p, role)) {
            return;
        }
        Patterns.collect(p, role);
        int count =
                (int)
                        RoleLifecycle.designs().stream()
                                .filter(k -> Patterns.collected(p, k))
                                .count();
        for (int n : new int[] {5, 15, 34}) {
            if (count >= n) {
                award(p, "set" + n);
            }
        }
    }

    static void separate(Player p, ItemStack stack) {
        if (!(p.level() instanceof ServerLevel) || !ledger(p).registry.matches(stack)) {
            return;
        }
        boolean enrolled =
                p.getUUID().equals(holder(stack)) && registered(p, id(stack)) && !dormant(p, stack);
        resetIdentity(stack);
        if (enrolled && CompanionEvents.registrationAllowed()) {
            adopt(p, stack);
        }
    }

    /** A freshly sewn doll belongs to its maker and starts a personal record immediately. */
    static void sewn(Player p, ItemStack stack) {
        mint(stack);
        UUID serial = id(stack);
        String maker = p.getGameProfile().getName(),
                date = LocalDate.now(ZoneOffset.UTC).toString();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> {
                    t.putUUID(HOLDER, p.getUUID());
                    t.putString(Bapp.ID + ":maker", maker);
                    t.putString(Bapp.ID + ":made", date);
                });
        ledger(p).registry.assign(stack);
        registerPersonal(p, stack, serial, p.getUUID());
        award(p, "sewn");
    }

    static CompanionLedger ledger(Player p) {
        return CompanionLedger.get((ServerLevel) p.level());
    }

    static CompoundTag record(Player p, ItemStack stack) {
        CompanionProfiles.changed(p);
        var r = child(records(p), id(stack).toString());
        r.putString("role", role(stack));
        r.putLong("seen", p.level().getGameTime());
        syncName(r, stack);
        return r;
    }

    static boolean syncName(CompoundTag r, ItemStack stack) {
        var name =
                stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString(48) : null;
        if (name == null ? !r.contains("name") : name.equals(r.getString("name"))) {
            return false;
        }
        if (name != null) {
            r.putString("name", name);
        } else {
            r.remove("name");
        }
        return true;
    }

    static void award(Player p, String key) {
        if (!(p instanceof ServerPlayer sp) || sp.connection == null) {
            return;
        }
        var a =
                sp.getServer()
                        .getAdvancements()
                        .get(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "companions/" + key));
        if (a != null) {
            sp.getAdvancements().award(a, "event");
        }
    }

    static int adjustTestBond(Player p, ItemStack stack, int points) {
        return CompanionProgress.adjustTestBond(p, stack, points);
    }

    public static void event(Player p, ItemStack stack, String key) {
        CompanionProgress.event(p, stack, key);
    }

    public static void second(Player p, ItemStack stack, Bond.Mode mode, double distance) {
        CompanionProgress.second(p, stack, mode, distance);
    }

    static void adventure(Player p, ItemStack stack, String key) {
        CompanionProgress.adventure(p, stack, key);
    }

    static int level(Player p, ItemStack stack) {
        return CompanionProgress.level(p, stack);
    }

    public static List<CompoundTag> snapshot(Player p) {
        return page(p, 0).rows();
    }

    static TabletItem.Page page(Player p, int requested) {
        return query(p, requested, Query.DEFAULT);
    }

    public enum Order implements TranslatableEnum {
        RECENT,
        BOND,
        TIME,
        MET;

        public Component getTranslatedName() {
            return Component.translatable(
                    Bapp.ID + ".album.order." + name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * Localized names can be resolved to role IDs by the client. Never trust a client-supplied
     * owner.
     */
    public record Query(
            String text, Set<String> roles, Order order, boolean carried, boolean sent) {
        public static final Query DEFAULT = new Query("", Set.of(), Order.RECENT, false, false);

        public Query {
            text = text.strip().toLowerCase(Locale.ROOT);
            roles = Set.copyOf(roles);
            Objects.requireNonNull(order);
        }

        boolean matches(String id, CompoundTag row) {
            boolean shortMatch = false;
            if (!text.isEmpty()) {
                try {
                    shortMatch =
                            shortId(UUID.fromString(id)).toLowerCase(Locale.ROOT).contains(text);
                } catch (IllegalArgumentException ignored) {
                    // A malformed UUID can still match the raw identifier or role below.
                }
            }
            return text.isEmpty()
                    || id.contains(text)
                    || row.getString("role").contains(text)
                    || shortMatch
                    || roles.contains(row.getString("role"))
                    || row.getString("name").toLowerCase(Locale.ROOT).contains(text);
        }

        long score(CompoundTag row) {
            return switch (order) {
                case RECENT -> row.getLong("seen");
                case BOND -> row.getInt("bond");
                case TIME -> row.getLong("time");
                case MET -> row.getCompound("memories").getLong("met");
            };
        }
    }

    public static TabletItem.Page query(Player p, int requested, Query query) {
        return CompanionProfiles.query(p, requested, query);
    }
}
