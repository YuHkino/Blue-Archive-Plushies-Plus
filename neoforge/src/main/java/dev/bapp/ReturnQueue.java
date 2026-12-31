package dev.bapp;

import java.util.*;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Detached death/void/timeout returns. Index the existing NBT once, never scan the queue per item
 * tick.
 */
final class ReturnQueue {
    private final CompanionLedger ledger;
    private final CompoundTag pending;
    private final Set<String> reserved = new HashSet<>();
    private boolean indexed;
    private final Map<String, Integer> cursors = new HashMap<>();
    private final LinkedHashSet<UUID> ready = new LinkedHashSet<>();
    private final DeathGuard deaths = new DeathGuard();

    ReturnQueue(CompanionLedger ledger, CompoundTag pending) {
        this.ledger = ledger;
        this.pending = pending;
    }

    int count() {
        return reserved.size();
    }

    int clean(boolean apply) {
        int count = 0;
        for (String owner : new ArrayList<>(pending.getAllKeys())) {
            if (pending.get(owner) instanceof ListTag list && list.isEmpty()) {
                count++;
                if (apply) {
                    pending.remove(owner);
                }
            }
        }
        if (count > 0 && apply) {
            ledger.setDirty();
        }
        return count;
    }

    CompoundTag save() {
        return pending.copy();
    }

    boolean contains(String id) {
        return reserved.contains(id);
    }

    void index(RegistryAccess registries) {
        if (indexed) {
            return;
        }
        indexed = true;
        ledger.desk.validateParcels(registries);
        for (String key : pending.getAllKeys()) {
            var queue = pending.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < queue.size(); i++) {
                var stack =
                        ItemStack.parseOptional(
                                registries, queue.getCompound(i).getCompound("item"));
                var serial = Companions.id(stack);
                if (serial == null) {
                    throw new IllegalStateException("Unreadable pending companion");
                }
                String id = serial.toString();
                indexDeath(key, queue.getCompound(i), id, stack);
                if (!reserved.add(id)
                        || ledger.desk.occupied(id)
                        || !ledger.registry.matches(stack)
                        || !key.equals(String.valueOf(Companions.holder(stack)))) {
                    ledger.safety.hold(id, "invalid_return");
                }
            }
        }
    }

    boolean enqueue(ItemEntity drop, UUID owner, String reason) {
        var stack = drop.getItem();
        if (owner == null || drop.isRemoved() || !ledger.registry.matches(stack)) {
            return false;
        }
        UUID holder = Companions.holder(stack);
        if (holder != null && !holder.equals(owner)) {
            return false;
        }
        index(drop.level().registryAccess());
        UUID serial = Companions.id(stack);
        if (serial == null || ledger.reserved(serial.toString())) {
            return false;
        }
        var entry = new CompoundTag();
        entry.put("item", stack.save(drop.level().registryAccess()));
        if (!"death".equals(reason)) {
            SourceWitness.mark(entry, drop);
        }
        if ("death".equals(reason)) {
            DeathGuard.mark(entry, drop);
        }
        entry.putString("reason", "death".equals(reason) ? "returned" : reason);
        if (!ledger.journal.begin(serial.toString(), "enqueue", owner)) {
            return false;
        }
        String key = owner.toString();
        var queue = pending.getList(key, Tag.TAG_COMPOUND);
        queue.add(entry);
        indexDeath(key, entry, serial.toString(), stack);
        pending.put(key, queue);
        reserved.add(serial.toString());
        ledger.desk.acquired(stack);
        ledger.journal.commit(serial.toString(), null);
        if (!"death".equals(reason)) {
            ledger.journal.source(serial.toString(), drop.getUUID());
        }
        ledger.setDirty();
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        return true;
    }

    /**
     * Only the exact duplicate of an operator-confirmed, physically held death return can be
     * settled.
     */
    boolean identicalDeath(Player player, ItemStack chosen, boolean settle) {
        String key = player.getStringUUID();
        var queue = pending.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < queue.size(); i++) {
            var entry = queue.getCompound(i);
            if (!entry.contains("deathWorld")) {
                continue;
            }
            var saved = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("item"));
            if (!ItemStack.matches(saved, chosen)) {
                continue;
            }
            if (settle) {
                forgetDeath(key, entry);
                queue.remove(i);
                if (queue.isEmpty()) {
                    pending.remove(key);
                }
                reserved.remove(ServiceDesk.key(chosen));
                ledger.setDirty();
            }
            return true;
        }
        return false;
    }

    ItemStack stored(Player owner, String id) {
        var queue = pending.getList(owner.getStringUUID(), Tag.TAG_COMPOUND);
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < queue.size(); i++) {
            var item =
                    ItemStack.parseOptional(
                            owner.registryAccess(), queue.getCompound(i).getCompound("item"));
            if (!id.equals(ServiceDesk.key(item))) {
                continue;
            }
            if (!found.isEmpty()) {
                return ItemStack.EMPTY;
            }
            found = item;
        }
        return found;
    }

    // Derived alongside the reservation index. Never used for delivery or persisted to disk.
    private final Map<String, Map<CompoundTag, ServiceDesk.Message>> deathViews = new HashMap<>();

    private void indexDeath(String owner, CompoundTag entry, String id, ItemStack stack) {
        if (entry.contains("deathWorld")) {
            deathViews
                    .computeIfAbsent(owner, k -> new IdentityHashMap<>())
                    .put(
                            entry,
                            new ServiceDesk.Message(id, 0, false, entry, Companions.role(stack)));
        }
    }

    private void forgetDeath(String owner, CompoundTag entry) {
        var messages = deathViews.get(owner);
        if (messages == null) {
            return;
        }
        messages.remove(entry);
        if (messages.isEmpty()) {
            deathViews.remove(owner);
        }
    }

    int deathCount(Player player) {
        index(player.registryAccess());
        return deathViews.getOrDefault(player.getStringUUID(), Map.of()).size();
    }

    void describeDeath(Player player, List<ServiceDesk.Message> list) {
        index(player.registryAccess());
        var messages = deathViews.get(player.getStringUUID());
        if (messages != null) {
            list.addAll(messages.values());
        }
    }

    // Player ticks may all align. Queue IDs only and resolve the current player after
    // respawn/dimension changes.
    void schedule(Player player) {
        if (pending.contains(player.getStringUUID())) {
            ready.add(player.getUUID());
        }
    }

    void advance(Function<UUID, Player> online) {
        var write = ledger.journal.delivery();
        if (write != null) {
            if (!write.work().isDone()) {
                return;
            }
            try {
                var player = online.apply(write.owner());
                if (player != null && player.getUUID().equals(write.owner())) {
                    deliver(player, true, write);
                }
            } finally {
                ledger.journal.releaseDelivery();
            }
            return;
        }
        if (ready.isEmpty()) {
            return;
        }
        var player = online.apply(ready.removeFirst());
        if (player != null) {
            deliver(player, ledger.journal.persistent(), null);
        }
    }

    void deliver(Player player) {
        deliver(player, false, null);
    }

    private void deliver(Player player, boolean staged, DeliveryWrite write) {
        String key = player.getStringUUID();
        if (!pending.contains(key) || !player.isAlive() || player.isSpectator()) {
            return;
        }
        index(player.registryAccess());
        var queue = pending.getList(key, Tag.TAG_COMPOUND);
        int next = Math.min(cursors.getOrDefault(key, queue.size() - 1), queue.size() - 1);
        // Rotate blocked entries. A player with thousands of parcels cannot monopolize a tick.
        int budget = Math.min(4, queue.size());
        if (write != null) {
            next = write.slot();
            if (next < 0
                    || next >= queue.size()
                    || !write.entry().equals(queue.getCompound(next))) {
                return;
            }
            budget = 1;
        }
        while (budget-- > 0 && !queue.isEmpty()) {
            int i = next < 0 || next >= queue.size() ? queue.size() - 1 : next;
            next = i - 1;
            cursors.put(key, next);
            int slot = player.getInventory().getFreeSlot();
            if (slot < 0) {
                return;
            }
            var entry = queue.getCompound(i);
            var stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("item"));
            if (!ledger.registry.matches(stack)) {
                continue;
            }
            var holder = Companions.holder(stack);
            if (holder != null && !player.getUUID().equals(holder)) {
                continue;
            }
            var serial = Companions.id(stack);
            if (serial == null) {
                continue;
            }
            String id = serial.toString();
            if (!reserved.contains(id)
                    || ledger.desk.occupied(id)
                    || deaths.waiting(player, id, entry, ledger)
                    || !CompanionRecovery.clear(ledger, player, id, entry)) {
                continue;
            }
            if (staged) {
                if (write == null) {
                    ledger.journal.stageDelivery(id, player.getUUID(), i, entry);
                    return;
                }
                if (!ledger.journal.publishDelivery(id)) {
                    return;
                }
            } else if (!ledger.journal.begin(id, "deliver", player.getUUID())) {
                return;
            }
            reserved.remove(id);
            player.getInventory().setItem(slot, stack);
            forgetDeath(key, entry);
            queue.remove(i);
            ledger.journal.commit(id, player);
            ledger.setDirty();
            Companions.event(player, stack, entry.getString("reason"));
            break; // At most one automatic delivery write per server tick across all dimensions.
        }
        if (queue.isEmpty()) {
            pending.remove(key);
            cursors.remove(key);
        }
    }
}
