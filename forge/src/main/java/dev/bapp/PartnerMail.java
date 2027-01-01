package dev.bapp;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.LevelResource;

/** Escrow is authoritative until the recipient's saved inventory proves delivery. */
final class PartnerMail {
    private static final int MAX_NOTE_LENGTH = 80;
    private static final int INBOX_LIMIT = 24;
    private static final String RECEIPT = CompanionIdentity.PREFIX + "receipt";

    static boolean receipt(CompoundTag row, ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        return row.hasUUID("receipt")
                ? row.getUUID("receipt").equals(CompanionIdentity.read(stack, RECEIPT))
                : !tag.contains(RECEIPT);
    }

    static boolean valid(CompoundTag m, UUID owner) {
        return m.hasUUID("from")
                && m.getUUID("from").equals(owner)
                && m.hasUUID("to")
                && m.contains("stack", 10)
                && !m.getCompound("stack").isEmpty()
                && (!m.contains("ticket") || m.hasUUID("ticket"))
                && switch (m.getString("kind")) {
                    case "gift" ->
                            !owner.equals(m.getUUID("to"))
                                    && m.getString("note").length() <= MAX_NOTE_LENGTH
                                    && DyeColor.byName(m.getString("color"), null) != null;
                    case "declined", "lost", "auto" -> owner.equals(m.getUUID("to"));
                    default -> false;
                };
    }

    static boolean send(Player p, Player to, DyeColor color, String note) {
        var stack = p.getOffhandItem();
        if (!(p.level() instanceof ServerLevel world)
                || to == null
                || p.getUUID().equals(to.getUUID())
                || to.isSpectator()) {
            return false;
        }

        if (note.length() > MAX_NOTE_LENGTH || note.chars().anyMatch(Character::isISOControl)) {
            return false;
        }

        if (!PartnerLife.owned(p, stack) || !Partners.canPlace(world, p, stack)) {
            return false;
        }
        var box =
                p.getInventory().items.stream()
                        .filter(i -> i.is(Bapp.GIFT.get()))
                        .findFirst()
                        .orElse(ItemStack.EMPTY);
        if (box.isEmpty()) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        if (ledger.parcels.getAllKeys().stream()
                        .map(ledger.parcels::getCompound)
                        .filter(
                                m ->
                                        m.getString("kind").equals("gift")
                                                && to.getUUID().equals(m.getUUID("to")))
                        .limit(INBOX_LIMIT)
                        .count()
                >= INBOX_LIMIT) {
            return false;
        }
        var m = new CompoundTag();
        m.putLong("day", 1 + p.getServer().overworld().getDayTime() / 24000);
        m.putString("sender", p.getGameProfile().getName());
        m.putString("recipient", to.getGameProfile().getName());
        m.putString("color", color.getName());
        m.putString("note", note);
        if (!reserve(world, stack, m, to.getUUID(), "gift")) {
            return false;
        }
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        box.shrink(1);
        p.getInventory().setChanged();
        to.sendSystemMessage(PartnerCommands.text("forge.arrival", p.getGameProfile().getName()));
        return true;
    }

    static boolean reserve(
            ServerLevel world, ItemStack stack, CompoundTag m, UUID to, String kind) {
        var ledger = PartnerLedger.get(world);
        var id = Partners.id(stack);
        if (!ledger.matches(stack) || (ledger.placed(id) || ledger.framed(id))) {
            return false;
        }
        m.putUUID("from", ledger.identity(id).getUUID("owner"));
        m.putUUID("to", to);
        m.putString("kind", kind);
        m.put("stack", stack.save(world.registryAccess()));
        if (!valid(m, m.getUUID("from"))) {
            return false;
        }
        ledger.parcels.put(id.toString(), m);
        ledger.index(id, m);
        ledger.record(id, "reserve_" + kind);
        ledger.flush(world);
        return true;
    }

    // Only an exact returned original can cancel an unclaimed recovery. Never synthesize an item.
    static boolean canReconcile(Player p, UUID id) {
        if (!(p.level() instanceof ServerLevel world) || !p.isAlive() || p.isSpectator()) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        var stack = p.getOffhandItem();
        var m = ledger.parcels.getCompound(id.toString());
        if (!id.equals(Partners.id(stack))
                || !ledger.authentic(stack)
                || ledger.placed(id)
                || ledger.framed(id)
                || !p.getUUID().equals(ledger.identity(id).getUUID("owner"))) {
            return false;
        }
        if (!Set.of("auto", "lost").contains(m.getString("kind")) || m.contains("ticket")) {
            return false;
        }
        if (!ItemStack.matches(
                        stack,
                        ItemStack.parse(world.registryAccess(), m.getCompound("stack"))
                                .orElse(ItemStack.EMPTY))
                || Partners.duplicate(p, id, stack)) {
            return false;
        }
        for (var other : world.getServer().getPlayerList().getPlayers()) {
            if (other != p && Partners.duplicate(other, id, null)) {
                return false;
            }
        }
        return true;
    }

    static boolean reconcile(Player p, UUID id) {
        if (!canReconcile(p, id)) {
            return false;
        }
        var world = (ServerLevel) p.level();
        var ledger = PartnerLedger.get(world);
        ledger.record(id, "reconcile");
        ledger.parcels.remove(id.toString());
        var queue = ledger.automatic.get(p.getUUID());
        if (queue != null && queue.remove(id) && queue.isEmpty()) {
            ledger.automatic.remove(p.getUUID());
        }
        ledger.flush(world);
        return true;
    }

    static boolean redirect(Player p, UUID id, boolean recall) {
        var world = (ServerLevel) p.level();
        var m = PartnerLedger.get(world).parcels.getCompound(id.toString());
        if (!p.isAlive()
                || p.isSpectator()
                || !"gift".equals(m.getString("kind"))
                || m.contains("ticket")
                || !m.getUUID(recall ? "from" : "to").equals(p.getUUID())) {
            return false;
        }
        m.putUUID("to", m.getUUID("from"));
        m.putString("kind", "declined");
        PartnerLedger.get(world).record(id, recall ? "recall" : "return");
        PartnerLedger.get(world).flush(world);
        return true;
    }

    private static void remember(PartnerLedger ledger, UUID player, UUID id, CompoundTag m) {
        var entries = ledger.history.getList(player.toString(), 10);
        var entry = new CompoundTag();
        entry.putUUID("serial", id);
        entry.putBoolean("sent", player.equals(m.getUUID("from")));
        for (String field : List.of("sender", "recipient", "note", "color")) {
            entry.putString(field, m.getString(field));
        }
        if (m.contains("day")) {
            entry.putLong("day", m.getLong("day"));
        }
        entries.add(0, entry);
        while (entries.size() > 8) {
            entries.remove(8);
        }
        ledger.history.put(player.toString(), entries);
    }

    static boolean claim(Player p, UUID id) {
        // Forge skips PlayerList.save for disconnected players. Do not issue a ticket in that
        // state.
        if (p instanceof ServerPlayer recipient && recipient.connection == null) {
            return false;
        }
        if (!p.isAlive() || p.isSpectator() || !(p.level() instanceof ServerLevel world)) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        var m = ledger.parcels.getCompound(id.toString());
        if (!m.hasUUID("to")
                || !p.getUUID().equals(m.getUUID("to"))
                || ledger.placed(id)
                || ledger.framed(id)
                || Partners.inEnderChest(p, id)
                || p.containerMenu instanceof SewingMenu menu
                        && id.equals(Partners.id(menu.doll()))) {
            return false;
        }
        var stack =
                ItemStack.parse(world.registryAccess(), m.getCompound("stack"))
                        .orElse(ItemStack.EMPTY);
        if (!id.equals(Partners.id(stack))
                || !ledger.authentic(stack)
                || !RoleLifecycle.interactive(Partners.role(stack))) {
            return false;
        }
        var inv = p.getInventory();
        int slot = inv.getFreeSlot();
        boolean resume = m.hasUUID("ticket");
        if (!resume && slot < 0) {
            return false;
        }
        for (var other : world.getServer().getPlayerList().getPlayers()) {
            if (other != p && Partners.duplicate(other, id, null)) {
                return false;
            }
        }
        UUID ticket = resume ? m.getUUID("ticket") : UUID.randomUUID();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> {
                    t.putUUID(CompanionIdentity.HOLDER, p.getUUID());
                    t.putUUID(RECEIPT, ticket);
                });
        // Only an exact previously staged stack can finish an interrupted handoff.
        boolean found = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var existing = inv.getItem(i);
            if (!id.equals(Partners.id(existing))) {
                continue;
            }
            if (found || !resume || !ItemStack.matches(stack, existing)) {
                return false;
            }
            found = true;
            stack = existing;
        }
        if (resume != found || id.equals(Partners.id(p.containerMenu.getCarried()))) {
            return false;
        }
        if (!resume) {
            m.putUUID("ticket", ticket);
            ledger.index(id, m);
            ledger.record(id, "ticket");
            ledger.flush(world);
            inv.setItem(slot, stack);
            inv.setChanged();
        }
        if (p instanceof ServerPlayer player && !saved(player, stack)) {
            return false;
        }
        var row = ledger.identity(id);
        boolean reunion = row.getCompound("profiles").contains(p.getUUID().toString());
        row.putUUID("receipt", ticket);
        ledger.transfer(id, p.getUUID());
        ledger.record(id, "claim_" + m.getString("kind"));
        ledger.parcels.remove(id.toString());
        var queue = ledger.automatic.get(p.getUUID());
        if (queue != null && queue.remove(id) && queue.isEmpty()) {
            ledger.automatic.remove(p.getUUID());
        }
        PartnerLife.met(p, stack);
        if ("gift".equals(m.getString("kind"))) {
            if (PartnerLife.history()) {
                ledger.rememberSender(id, m.getUUID("from"));
            }
            remember(ledger, m.getUUID("from"), id, m);
            remember(ledger, p.getUUID(), id, m);
            PartnerLife.event(p, stack, "gift");
            if (reunion) {
                PartnerLife.event(p, stack, "reunion");
            }
        } else {
            PartnerLife.event(p, stack, "returned");
            if (m.getBoolean("void")) {
                PartnerLife.event(p, stack, "void");
            }
        }
        ledger.flush(world);
        return true;
    }

    private static boolean saved(ServerPlayer p, ItemStack stack) {
        var server = p.getServer();
        server.getPlayerList().save(p);
        var path = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(p.getUUID() + ".dat");
        try {
            var data = NbtIo.readCompressed(path, NbtAccounter.create(64L * 1024 * 1024));
            return data.getList("Inventory", 10).stream()
                    .anyMatch(
                            t ->
                                    ItemStack.matches(
                                            stack,
                                            ItemStack.parse(p.registryAccess(), t)
                                                    .orElse(ItemStack.EMPTY)));
        } catch (IOException error) {
            LogUtils.getLogger().error("BAPP delivery paused for {}", Partners.id(stack), error);
            return false;
        }
    }
}
