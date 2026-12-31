package dev.bapp;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Only a detached stack may be claimed. Sightings alone never grant an item. */
public final class ServiceDesk {
    private static final int MAX_NOTE_LENGTH = 80;
    private static final int INBOX_LIMIT = 24;
    private static final int MAX_GIFT_COLOR = 3;
    final DropTracker drops;
    private final CompoundTag rows;
    private final Map<String, String> tickets = new HashMap<>();

    private void indexTicket(String id, CompoundTag row) {
        if (!row.contains("parcel") || !row.contains("ticket")) {
            return;
        }
        var other = tickets.putIfAbsent(row.getString("ticket"), id);
        if (other != null && !other.equals(id)) {
            ledger.safety.hold(other, "duplicate_ticket");
            ledger.safety.hold(id, "duplicate_ticket");
        }
    }

    private final CompanionLedger ledger;

    ServiceDesk(CompanionLedger ledger, CompoundTag data) {
        this.ledger = ledger;
        rows = data;
        drops = new DropTracker(ledger, rows);
        for (String id : rows.getAllKeys()) {
            indexTicket(id, rows.getCompound(id));
        }
    }

    int size() {
        return rows.size();
    }

    CompoundTag save() {
        return rows.copy();
    }

    void validateParcels(RegistryAccess registries) {
        for (String id : rows.getAllKeys()) {
            var row = rows.getCompound(id);
            if ("transit".equals(row.getString("state"))) {
                row.putString("state", "unknown");
                ledger.setDirty();
            }
            if (!row.contains("parcel")) {
                continue;
            }
            var item = ItemStack.parseOptional(registries, row.getCompound("parcel"));
            if (!ledger.registry.matches(item)
                    || !id.equals(key(item))
                    || !row.getString("role").equals(Companions.role(item))
                    || !row.getString("owner").equals(String.valueOf(Companions.holder(item)))) {
                ledger.safety.hold(id, "invalid_parcel");
            }
        }
    }

    public static ServiceDesk of(Player p) {
        return CompanionLedger.get((ServerLevel) p.level()).desk;
    }

    static boolean permitted(Player p, ItemStack stack) {
        if (!(stack.getItem() instanceof PlushItem)
                || p.level().isClientSide
                || DollKind.standard(stack)) {
            return true;
        }
        var ledger = CompanionLedger.get((ServerLevel) p.level());
        var serial = Companions.id(stack);
        if (!ledger.registry.matches(stack)
                || serial != null && ledger.reserved(serial.toString())) {
            return false;
        }
        if (!CompanionEvents.BIND.get()) {
            return true;
        }
        var owner = Companions.holder(stack);
        return owner == null || p.getUUID().equals(owner);
    }

    public static void picked(ItemEntityPickupEvent.Post event) {
        var original = event.getOriginalStack();
        var player = event.getPlayer();
        if (!(original.getItem() instanceof PlushItem)
                || !event.getCurrentStack().isEmpty()
                || !(player.level() instanceof ServerLevel)
                || Companions.id(original) == null) {
            return;
        }
        // Post supplies a defensive copy. Update the stack actually accepted by the inventory.
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!ItemStack.matches(original, stack) || !permitted(player, stack)) {
                continue;
            }
            Companions.reactivate(player, stack);
            Companions.acquire(player, stack);
            of(player).acquired(stack);
            inventory.setChanged();
            return;
        }
    }

    public static void joined(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && event.getEntity() instanceof ItemEntity drop
                && drop.getItem().getItem() instanceof PlushItem
                && !DollKind.standard(drop.getItem())) {
            var ledger = CompanionLedger.get(level);
            ledger.transit.checkAnchor(Companions.id(drop.getItem()));
            ledger.desk.drops.watch(drop, drop.getItem(), owner(drop));
        }
    }

    public static void pickup(ItemEntityPickupEvent.Pre e) {
        var stack = e.getItemEntity().getItem();
        if (!(stack.getItem() instanceof PlushItem) || DollKind.standard(stack)) {
            return;
        }
        if (!permitted(e.getPlayer(), stack)) {
            e.setCanPickup(TriState.FALSE);
        }
    }

    public static void breaking(BlockEvent.BreakEvent e) {
        if (e.getLevel().getBlockEntity(e.getPos()) instanceof PlushEntity plush
                && !plush.allowed(e.getPlayer())) {
            e.setCanceled(true);
        }
    }

    static String key(ItemStack s) {
        return String.valueOf(Companions.id(s));
    }

    void acquired(ItemStack stack) {
        if (Companions.id(stack) == null) {
            return;
        }
        String id = key(stack);
        if (!rows.contains(id) || !ledger.registry.matches(stack)) {
            return;
        }
        var row = rows.getCompound(id);
        if (!row.contains("parcel")) {
            rows.remove(id);
            ledger.setDirty();
        }
    }

    static UUID owner(ItemEntity drop) {
        return Companions.holder(drop.getItem());
    }

    public static void expire(ItemExpireEvent event) {
        var drop = event.getEntity();
        if (event.getExtraLife() > 0
                || !(drop.level() instanceof ServerLevel level)
                || !(drop.getItem().getItem() instanceof PlushItem)
                || DollKind.standard(drop.getItem())) {
            return;
        }
        var ledger = CompanionLedger.get(level);
        UUID owner = owner(drop);
        if (owner == null) {
            return;
        }
        boolean stored =
                CompanionEvents.AUTO.get()
                        ? ledger.recover(drop, owner, "returned")
                        : ledger.desk.deposit(drop, owner);
        if (!stored && !drop.isRemoved()) {
            event.addExtraLife(200);
        }
    }

    public static void leave(EntityLeaveLevelEvent e) {
        if (e.getLevel() instanceof ServerLevel level
                && e.getEntity() instanceof ItemEntity drop
                && !DollKind.standard(drop.getItem())
                && (drop.getItem().getItem() instanceof PlushItem || drop.getItem().isEmpty())) {
            CompanionLedger.get(level).desk.drops.leave(level, drop);
        }
    }

    static String name(Player p) {
        return p.getGameProfile().getName();
    }

    boolean occupied(String id) {
        return rows.getCompound(id).contains("parcel");
    }

    void eraseSerial(String id) {
        rows.remove(id);
        ledger.setDirty();
    }

    private static int boxes(Player p) {
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).is(Bapp.GIFT.get())) {
                return i;
            }
        }
        return -1;
    }

    public boolean send(Player from, Player to, String note, int color, String expected) {
        var stack = from.getOffhandItem();
        int box = boxes(from);
        if (from.getUUID().equals(to.getUUID())
                || to.isSpectator()
                || from.isSpectator()
                || !from.isAlive()) {
            return false;
        }

        if (!(stack.getItem() instanceof PlushItem)
                || stack.getCount() != 1
                || !permitted(from, stack)) {
            return false;
        }

        if (box < 0
                || note.length() > MAX_NOTE_LENGTH
                || !note.equals(StringUtil.filterText(note))
                || color < 0
                || color > MAX_GIFT_COLOR) {
            return false;
        }

        if (Companions.id(stack) == null
                || !key(stack).equals(expected)
                || !from.getUUID().equals(Companions.holder(stack))
                || !ledger.registry.transferable(from, stack)) {
            return false;
        }
        int inbox = 0;
        for (String k : rows.getAllKeys()) {
            if (to.getStringUUID().equals(rows.getCompound(k).getString("to"))
                    && ++inbox >= INBOX_LIMIT) {
                return false;
            }
        }
        var row = new CompoundTag();
        row.putString("state", "gift");
        row.putString("owner", from.getStringUUID());
        row.putString("to", to.getStringUUID());
        row.putString("fromName", name(from));
        row.putString("toName", name(to));
        row.putString("note", note);
        row.putInt("color", color);
        row.putLong("day", 1 + from.getServer().overworld().getDayTime() / 24000);
        row.putString("role", Companions.role(stack));
        row.putString("ticket", UUID.randomUUID().toString());
        row.put("parcel", stack.save(from.registryAccess()));
        if (!ledger.journal.begin(expected, "send", from.getUUID())) {
            return false;
        }
        from.getInventory().getItem(box).shrink(1);
        from.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        rows.put(expected, row);
        indexTicket(expected, row);
        ledger.journal.commit(expected, from);
        to.displayClientMessage(
                Component.translatable(Bapp.ID + ".album.arrival", name(from)), false);
        return true;
    }

    public boolean handle(Player p, String ticket, String action) {
        if (!p.isAlive() || p.isSpectator() || ticket.length() != 36) {
            return false;
        }
        String id = tickets.get(ticket);
        if (id == null) {
            return false;
        }
        var r = rows.getCompound(id);
        if (!ticket.equals(r.getString("ticket"))
                || !r.contains("parcel")
                || ledger.safety.blocked(id)
                || "unknown".equals(r.getString("state"))) {
            return false;
        }
        boolean owner = p.getStringUUID().equals(r.getString("owner"));
        boolean recipient = p.getStringUUID().equals(r.getString("to"));
        if (ledger.returns.contains(id) || !ledger.registry.active(id) || !(owner || recipient)) {
            return false;
        }
        if ("gift".equals(r.getString("state")) && !validGift(r)) {
            return false;
        }
        if ("decline".equals(action) && recipient && "gift".equals(r.getString("state"))) {
            r.remove("to");
            r.putString("state", "declined");
            tickets.remove(ticket);
            r.putString("ticket", UUID.randomUUID().toString());
            indexTicket(id, r);
            ledger.setDirty();
            return true;
        }
        if (!"claim".equals(action)) {
            return false;
        }
        var s = CompanionRecovery.checked(ledger, p, id, r);
        if (s.isEmpty() || !CompanionRecovery.clear(ledger, p, id, r)) {
            return false;
        }
        if (recipient && !"gift".equals(r.getString("state"))) {
            return false;
        }
        int slot = p.getInventory().getFreeSlot();
        if (slot < 0 || !ledger.journal.begin(id, recipient ? "accept" : "claim", p.getUUID())) {
            return false;
        }
        tickets.remove(ticket);
        rows.remove(id);
        ledger.setDirty();
        if (recipient) {
            var total = ledger.edit(id);
            if (CompanionEvents.history()) {
                var stamp = new CompoundTag();
                for (String k :
                        List.of("day", "fromName", "toName", "color", "note", "owner", "to")) {
                    stamp.put(k, r.get(k).copy());
                }
                var history = total.getList("gifts", Tag.TAG_COMPOUND);
                history.add(stamp);
                total.put("gifts", history);
                CompanionProfiles.giftsChanged();
            } else {
                total.putInt("unlistedGifts", total.getInt("unlistedGifts") + 1);
            }
            Companions.transfer(p, s);
        }
        p.getInventory().setItem(slot, s);
        ledger.journal.commit(id, p, recipient);
        Companions.acquire(p, s);
        if (recipient) {
            Companions.event(p, s, "gift");
        } else if (!r.contains("fromName")) {
            Companions.event(p, s, "returned");
        }
        return true;
    }

    private static boolean validGift(CompoundTag row) {
        for (String key : List.of("owner", "to", "note", "fromName", "toName")) {
            if (!row.contains(key, Tag.TAG_STRING)) {
                return false;
            }
        }
        return row.contains("color", Tag.TAG_INT)
                && row.contains("day", Tag.TAG_LONG)
                && !row.getString("to").equals(row.getString("owner"));
    }

    boolean deposit(ItemEntity drop, UUID owner) {
        var s = drop.getItem();
        if (drop.isRemoved()
                || !ledger.registry.matches(s)
                || Companions.id(s) == null
                || owner == null
                || ledger.reserved(key(s))
                || Companions.holder(s) != null && !owner.equals(Companions.holder(s))) {
            return false;
        }
        var row = new CompoundTag();
        row.putString("state", "safe");
        row.putString("owner", owner.toString());
        row.putString("role", Companions.role(s));
        row.putString("ticket", UUID.randomUUID().toString());
        row.put("parcel", s.save(drop.level().registryAccess()));
        DropTracker.locate(row, drop);
        SourceWitness.mark(row, drop);
        if (!ledger.journal.begin(key(s), "deposit", owner)) {
            return false;
        }
        rows.put(key(s), row);
        indexTicket(key(s), row);
        ledger.journal.commit(key(s), null);
        ledger.journal.source(key(s), drop.getUUID());
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }

    public List<CompoundTag> snapshot(Player p) {
        return page(p, 0).rows();
    }

    int messageCount(Player player) {
        int count = ledger.returns.deathCount(player);
        var user = player.getStringUUID();
        for (String id : rows.getAllKeys()) {
            var row = rows.getCompound(id);
            if (user.equals(row.getString("to")) || user.equals(row.getString("owner"))) {
                count++;
            }
        }
        return count;
    }

    // A page owns only sort keys until its 128 visible rows have been selected.
    record Message(String id, long day, boolean actionable, CompoundTag row, String deathRole) {
        private static final Comparator<Message> ORDER =
                Comparator.comparing(Message::actionable)
                        .reversed()
                        .thenComparing(Comparator.comparingLong(Message::day).reversed())
                        .thenComparing(Message::id);

        CompoundTag view(String user, CompanionSafety safety) {
            var view = new CompoundTag();
            view.putString("id", id);
            if (deathRole != null) {
                view.putString("role", deathRole);
                view.putString("world", row.getString("deathWorld"));
                view.putString("pos", BlockPos.of(row.getLong("deathPos")).toShortString());
                view.putString("state", "death");
            } else {
                for (String k :
                        List.of(
                                "role",
                                "state",
                                "day",
                                "note",
                                "color",
                                "fromName",
                                "toName",
                                "world",
                                "pos")) {
                    if (row.contains(k)) {
                        view.put(k, row.get(k).copy());
                    }
                }
                if (actionable) {
                    view.putString("ticket", row.getString("ticket"));
                }
                if (user.equals(row.getString("to"))) {
                    view.putString("state", "inbox");
                }
            }
            if (safety.blocked(id)) {
                view.putString("state", "conflict");
            }
            return view;
        }
    }

    TabletItem.Page page(Player p, int requested) {
        var list = new ArrayList<Message>();
        String user = p.getStringUUID();
        for (String id : rows.getAllKeys()) {
            var row = rows.getCompound(id);
            if (!user.equals(row.getString("to")) && !user.equals(row.getString("owner"))) {
                continue;
            }
            boolean actionable =
                    row.contains("parcel")
                            && row.contains("ticket", Tag.TAG_STRING)
                            && !ledger.safety.blocked(id);
            list.add(new Message(id, row.getLong("day"), actionable, row, null));
        }
        ledger.returns.describeDeath(p, list);
        list.sort(Message.ORDER);
        int index = TabletItem.index(requested, list.size());
        int start = index / 128 * 128;
        var views =
                list.subList(start, Math.min(start + 128, list.size())).stream()
                        .map(message -> message.view(user, ledger.safety))
                        .toList();
        return new TabletItem.Page(views, index, list.size());
    }

    ItemStack stored(Player owner, String id) {
        var row = rows.getCompound(id);
        if (!row.contains("parcel") || !owner.getStringUUID().equals(row.getString("owner"))) {
            return ItemStack.EMPTY;
        }
        return ItemStack.parseOptional(owner.registryAccess(), row.getCompound("parcel"));
    }

    String status(String id) {
        return rows.getCompound(id).getString("state");
    }
}
