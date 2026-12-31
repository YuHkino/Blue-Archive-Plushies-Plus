package dev.bapp;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletionException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Write-ahead custody intent + independent world and player receipts. Never replay an item
 * automatically.
 */
final class CompanionJournal {
    private final CompanionLedger ledger;
    private final CompoundTag receipts;
    private final Map<String, String> pending = new HashMap<>();
    private final Map<UUID, Set<String>> byPlayer = new HashMap<>();
    private JournalStore store;
    private boolean unavailable;
    private DeliveryWrite delivery;

    boolean persistent() {
        return store != null;
    }

    DeliveryWrite delivery() {
        return delivery;
    }

    void stageDelivery(String id, UUID owner, int slot, CompoundTag entry) {
        if (delivery != null
                || unavailable
                || pending.containsKey(id)
                || ledger.safety.blocked(id)) {
            return;
        }
        var data = intent(id, "deliver", owner);
        delivery = DeliveryWrite.stage(store, data, owner, slot, entry);
    }

    // Releasing a cancelled write leaves only an ignored, reusable .tmp; the queue is still
    // authoritative.
    void releaseDelivery() {
        if (delivery == null) {
            return;
        }
        try {
            delivery.work().join();
        } catch (CompletionException e) {
            LogUtils.getLogger()
                    .error("BAPP could not stage return {}; parcel retained", delivery.id(), e);
        } finally {
            delivery = null;
        }
    }

    boolean publishDelivery(String id) {
        if (delivery == null
                || !delivery.id().equals(id)
                || !delivery.work().isDone()
                || delivery.work().isCompletedExceptionally()
                || ledger.safety.blocked(id)) {
            return false;
        }
        try {
            delivery.work().join().publish();
            pending.put(id, delivery.token());
            return true;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("BAPP could not publish return {}; parcel retained", id, e);
            return false;
        }
    }

    String stats() {
        return "receipts="
                + receipts.size()
                + " packs="
                + store.packs()
                + " available="
                + !unavailable
                + " damaged="
                + store.damaged()
                + " conflicts="
                + store.conflicts();
    }

    boolean damaged(String id) {
        return unavailable || store != null && store.blocked(id);
    }

    void finish() {
        releaseDelivery();
    }

    int audit() {
        int errors = 0;
        for (String id : receipts.getAllKeys()) {
            var token = receipts.getCompound(id).getString("token");
            if (!JournalFiles.canonical(token)
                    || !JournalFiles.canonical(id)
                    || !ledger.registry.active(id) && ledger.reserved(id)) {
                errors++;
            }
        }
        return errors;
    }

    CompanionJournal(CompanionLedger ledger, CompoundTag receipts) {
        this.ledger = ledger;
        this.receipts = receipts;
        for (String id : receipts.getAllKeys()) {
            var entry = receipts.getCompound(id);
            if (entry.hasUUID("player")) {
                index(entry.getUUID("player"), id);
            }
            if (entry.hasUUID("sender")) {
                index(entry.getUUID("sender"), id);
            }
            for (String owner : entry.getCompound("priorSenders").getAllKeys()) {
                if (JournalFiles.canonical(owner)) {
                    index(UUID.fromString(owner), id);
                }
            }
        }
    }

    private void index(UUID player, String id) {
        byPlayer.computeIfAbsent(player, k -> new HashSet<>()).add(id);
    }

    CompoundTag save() {
        return receipts.copy();
    }

    void attach(ServerLevel level) {
        if (store == null) {
            open(
                    level.getServer()
                            .getWorldPath(LevelResource.ROOT)
                            .resolve("data")
                            .resolve(Bapp.ID + "_journal"));
        }
    }

    void open(Path directory) {
        store = new JournalStore(directory);
        try {
            var missing = new HashSet<>(receipts.getAllKeys());
            store.check(
                    (id, token) -> {
                        missing.remove(id);
                        if (token.isEmpty()
                                || !token.equals(receipts.getCompound(id).getString("token"))) {
                            ledger.safety.hold(id, "journal_mismatch");
                        }
                    });
            for (String id : missing) {
                ledger.safety.hold(id, "journal_missing");
            }
        } catch (IOException | RuntimeException ex) {
            unavailable = true;
            LogUtils.getLogger().error("BAPP cannot verify custody journal; transfers paused", ex);
        }
    }

    // A receipt identifies a transition, not a second representation of the item.
    private CompoundTag intent(String id, String action, UUID owner) {
        var token = UUID.randomUUID().toString();
        var intent = new CompoundTag();
        intent.putString("phase", "prepared");
        intent.putString("token", token);
        String previous = ledger.registry.owner(id);
        if (!previous.isEmpty()) {
            intent.putUUID("registered", UUID.fromString(previous));
        }
        intent.putString("action", action);
        intent.putString("id", id);
        intent.putUUID("owner", owner);
        return intent;
    }

    boolean begin(String id, String action, UUID owner) {
        if (unavailable
                || ledger.safety.blocked(id)
                || pending.containsKey(id)
                || delivery != null && delivery.reserves(id)) {
            return false;
        }
        var intent = intent(id, action, owner);
        try {
            if (store != null) {
                store.write(id, intent);
            }
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().error("BAPP custody write failed for {}; source retained", id, ex);
            return false;
        }
        pending.put(id, intent.getString("token"));
        return true;
    }

    void commit(String id, Player actor) {
        commit(id, actor, false);
    }

    void commit(String id, Player actor, boolean acceptedGift) {
        String token = Objects.requireNonNull(pending.remove(id));
        var receipt = new CompoundTag();
        receipt.putString("token", token);
        receipt.putString("phase", "applied");
        var previous = receipts.getCompound(id);
        for (String key : List.of("player", "sender")) {
            if (previous.hasUUID(key)) {
                UUID old = previous.getUUID(key);
                var ids = byPlayer.get(old);
                if (ids != null && ids.remove(id) && ids.isEmpty()) {
                    byPlayer.remove(old);
                }
            }
        }
        // One removal token per distinct former sender, not a list of snapshots.
        var prior = previous.getCompound("priorSenders");
        if (previous.hasUUID("sender")) {
            UUID old = previous.getUUID("sender");
            prior.putString(old.toString(), previous.getString("sent"));
            index(old, id);
        }
        if (actor != null) {
            prior.remove(actor.getStringUUID());
        }
        if (!prior.isEmpty()) {
            receipt.put("priorSenders", prior);
        }
        if (previous.hasUUID("sourceDrop")) {
            receipt.putUUID("sourceDrop", previous.getUUID("sourceDrop"));
        }
        if (acceptedGift
                && previous.hasUUID("player")
                && actor != null
                && !actor.getUUID().equals(previous.getUUID("player"))) {
            var sender = previous.getUUID("player");
            index(sender, id);
            receipt.putUUID("sender", sender);
            receipt.putString("sent", previous.getString("token"));
        }
        if (actor != null) {
            index(actor.getUUID(), id);
            receipt.putUUID("player", actor.getUUID());
            playerReceipts(actor).putString(id, token);
        }
        receipts.put(id, receipt);
        ledger.setDirty();
    }

    void source(String id, UUID entity) {
        receipts.getCompound(id).putUUID("sourceDrop", entity);
        ledger.setDirty();
    }

    boolean returnedSource(String id, UUID entity) {
        var receipt = receipts.getCompound(id);
        return receipt.hasUUID("sourceDrop") && entity.equals(receipt.getUUID("sourceDrop"));
    }

    private static CompoundTag playerReceipts(Player p) {
        return Companions.child(Patterns.data(p), "custodyReceipts");
    }

    void login(Player player) {
        var ids = byPlayer.get(player.getUUID());
        var saved = playerReceipts(player);
        // Prune superseded player receipts only when the newer world receipt is verified.
        for (String id : new HashSet<>(saved.getAllKeys())) {
            if (!unavailable
                    && receipts.contains(id)
                    && !ledger.safety.blocked(id)
                    && (ids == null || !ids.contains(id))) {
                saved.remove(id);
            }
        }
        if (ids == null) {
            return;
        }
        for (var id : ids) {
            var expected = receipts.getCompound(id);
            var prior = expected.getCompound("priorSenders");
            if (prior.contains(player.getStringUUID())
                    && !prior.getString(player.getStringUUID()).equals(saved.getString(id))) {
                ledger.safety.hold(id, "sender_rollback");
            }
            if (expected.hasUUID("sender")
                    && player.getUUID().equals(expected.getUUID("sender"))
                    && !expected.getString("sent").equals(saved.getString(id))) {
                ledger.safety.hold(id, "sender_rollback");
            }
            if (expected.hasUUID("player")
                    && player.getUUID().equals(expected.getUUID("player"))
                    && !expected.getString("token").equals(saved.getString(id))) {
                ledger.safety.hold(id, "player_rollback");
            }
        }
    }

    boolean applied(String id, CompoundTag intent) {
        return intent.contains("token")
                && intent.getString("token").equals(receipts.getCompound(id).getString("token"));
    }

    CompoundTag evidence(String id) {
        try {
            if (store != null) {
                var record = store.read(id);
                if (id.equals(record.getString("id"))) {
                    return record;
                }
            }
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("BAPP could not read custody evidence for {}", id, error);
        }
        return new CompoundTag();
    }
}
