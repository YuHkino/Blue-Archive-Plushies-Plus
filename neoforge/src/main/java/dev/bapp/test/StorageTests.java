package dev.bapp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class StorageTests {
    @GameTest(template = "empty")
    public static void sessionIndexes(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(h.getLevel());
        var item = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, item);
        var serial = Companions.id(item);
        var copies = ledger.copies;
        p.getInventory().setItem(0, item);
        copies.inspect(p, item, copies.begin(p));
        p.getInventory().setItem(0, ItemStack.EMPTY);
        q.getInventory().setItem(0, item);
        h.assertTrue(
                serial.equals(copies.inspect(q, item, copies.begin(q))),
                "stale carrier blocked a move");
        var duplicate = item.copy();
        p.getInventory().setItem(0, duplicate);
        h.assertTrue(
                copies.inspect(p, duplicate, copies.begin(p)) == null
                        && ledger.safety.blocked(serial.toString()),
                "live duplicate not isolated");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void profileScale(GameTestHelper h) throws IOException {
        for (int size : new int[] {100, 1000, 5000, 10000}) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var all = Companions.records(player);
            for (int i = 0; i < size; i++) {
                var item = new ItemStack(Bapp.PLUSHIES.get("hina").get());
                Companions.adopt(player, item);
                var row = all.getCompound(ServiceDesk.key(item));
                row.putString("role", "hina");
                row.putLong("seen", i);
            }
            var bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(all, bytes);
            long queried = System.nanoTime();
            var first = Companions.page(player, 0);
            long paged = System.nanoTime();
            var next = Companions.page(player, 64);
            long end = System.nanoTime();
            var favorite = UUID.fromString(next.rows().getFirst().getString("fullSerial"));
            h.assertTrue(
                    Companions.toggleStar(player, favorite)
                            && !Companions.page(player, 64)
                                    .rows()
                                    .getFirst()
                                    .getString("fullSerial")
                                    .equals(favorite.toString()),
                    "favorite did not invalidate page order");
            h.assertTrue(
                    all.size() == size
                            && first.rows().size() == 64
                            && next.rows().size() == Math.min(64, size - 64)
                            && !first.rows()
                                    .getFirst()
                                    .getString("fullSerial")
                                    .equals(next.rows().getFirst().getString("fullSerial")),
                    "profile page mismatch");
            com.mojang.logging.LogUtils.getLogger()
                    .info(
                            "BAPP profileScale n={} gzip={} firstUs={} nextUs={}",
                            size,
                            bytes.size(),
                            (paged - queried) / 1000,
                            (end - paged) / 1000);
        }
        h.succeed();
    }

    // Exercise real serialized parcels without populating the test world's registry or writing 10k
    // transactions.
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void mailboxScale(GameTestHelper h) {
        for (int n : new int[] {1000, 10000}) {
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var registries = h.getLevel().registryAccess();
            var root = new CompanionLedger().save(new CompoundTag(), registries);
            var queue = new ListTag();
            root.getCompound("pending").put(p.getStringUUID(), queue);
            var sample = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(p, sample);
            for (int i = 0; i < n; i++) {
                var mail = Companions.child(root.getCompound("desk"), key(i));
                mail.putString("owner", p.getStringUUID());
                mail.putString("role", "hina");
                mail.putString("state", "unknown");
                mail.putLong("day", i + 1L);
                var serial = new UUID(2, i);
                var identity = Companions.child(root.getCompound("identities"), serial.toString());
                identity.putUUID("owner", p.getUUID());
                identity.putString("role", "hina");
                CustomData.update(
                        DataComponents.CUSTOM_DATA,
                        sample,
                        t -> t.putUUID(Bapp.ID + ":serial", serial));
                var entry = new CompoundTag();
                entry.put("item", sample.save(registries));
                entry.putString("deathWorld", "minecraft:overworld");
                entry.putLong("deathPos", i);
                queue.add(entry);
            }
            var ledger = new CompanionLedger(root);
            ledger.returns.index(registries);
            var desk = ledger.desk;
            h.assertTrue(
                    ledger.returns.count() == n && desk.messageCount(p) == 2 * n, "queue count");
            var first = desk.page(p, 0);
            h.assertTrue(
                    first.rows().size() == 128
                            && key(n - 1).equals(first.rows().getFirst().getString("id")),
                    "mail sort");
            long[] times = new long[5];
            for (int i = 0; i < times.length; i++) {
                long start = System.nanoTime();
                var page = desk.page(p, Integer.MAX_VALUE);
                times[i] = (System.nanoTime() - start) / 1000;
                h.assertTrue(
                        page.total() == 2 * n
                                && page.index() == 2 * n - 1
                                && page.rows().size() <= 128
                                && page.rows()
                                        .getLast()
                                        .getString("id")
                                        .equals(new UUID(2, n - 1).toString())
                                && !page.rows().getLast().contains("item"),
                        "death page");
            }
            var lastId = new UUID(2, n - 1).toString();
            ledger.safety.hold(lastId, "test");
            h.assertTrue(
                    desk.page(p, Integer.MAX_VALUE)
                            .rows()
                            .getLast()
                            .getString("state")
                            .equals("conflict"),
                    "stale custody status");
            ledger.safety.release(lastId);
            ledger.deliver(p);
            h.assertTrue(
                    desk.messageCount(p) == 2 * n - 1
                            && lastId.equals(ServiceDesk.key(p.getMainHandItem())),
                    "stale death index after delivery");
            Arrays.sort(times);
            com.mojang.logging.LogUtils.getLogger()
                    .info("BAPP mailboxScale n={}+{} medianUs={}", n, n, times[2]);
        }
        h.succeed();
    }

    private static String key(int i) {
        return new UUID(0, i).toString();
    }

    private static CompoundTag intent(String id) {
        var entry = new CompoundTag();
        entry.putString("id", id);
        entry.putString("token", UUID.randomUUID().toString());
        return entry;
    }

    @GameTest(template = "empty")
    public static void storageScale(GameTestHelper h) {
        for (int size : new int[] {10000, 50000}) {
            storageRoundTrip(h, size);
        }
        h.succeed();
    }

    private static void storageRoundTrip(GameTestHelper h, int size) {
        long start = System.nanoTime();
        var root = new CompanionLedger().save(new CompoundTag(), h.getLevel().registryAccess());
        var identities = new CompoundTag();
        var receipts = new CompoundTag();
        for (int i = 0; i < size; i++) {
            String id = key(i);
            var owner = new UUID(1, i / 10);
            var entry = Companions.child(identities, id);
            entry.putUUID("owner", owner);
            entry.putString("role", "hina");
            var receipt = Companions.child(receipts, id);
            receipt.putUUID("player", owner);
            receipt.putString("token", key(i + 1));
        }
        root.put("identities", identities);
        root.put("receipts", receipts);
        var ledger = new CompanionLedger(root);
        ledger.safety.hold(key(0), "test");
        h.assertTrue(ledger.cleanup(true) == 0, "unexpected cleanup");
        var saved = ledger.save(new CompoundTag(), h.getLevel().registryAccess());
        var copy = new CompanionLedger(saved);
        h.assertTrue(
                copy.registry.size() == size
                        && copy.journal.audit() == 0
                        && saved.getCompound("receipts").size() == size
                        && !saved.contains("offline")
                        && !saved.contains("generations")
                        && !saved.contains("retired")
                        && copy.safety.blocked(key(0)),
                "lost evidence or obsolete index");
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "BAPP storageScale {} records, {} owners, {} ms",
                        size,
                        size / 10,
                        (System.nanoTime() - start) / 1000000);
    }

    @GameTest(template = "empty")
    public static void journalRoundTrip(GameTestHelper h) throws IOException {
        var dir = Files.createTempDirectory("bapp-journal-");
        var single = dir.resolve(key(1) + ".nbt");
        var pack = dir.resolve("pack-1.nbt");
        try {
            var store = new JournalStore(dir);
            var old = intent(key(1));
            store.write(key(1), old);
            var other = intent(key(1025));
            store.write(key(1025), other);
            var updated = intent(key(1));
            store.write(key(1), updated);
            var reopened = new JournalStore(dir);
            var seen = new HashSet<String>();
            reopened.check((id, t) -> seen.add(id));
            h.assertTrue(
                    reopened.packs() == 1
                            && seen.size() == 2
                            && updated.equals(reopened.read(key(1)))
                            && other.equals(reopened.read(key(1025))),
                    "shard collision");
            JournalFiles.write(single, old);
            try {
                reopened.check((id, t) -> {});
                h.fail("unexpected journal accepted");
            } catch (IOException expected) {
                h.assertTrue(JournalFiles.read(single).equals(old), "unknown journal overwritten");
            }
            var broken = new CompoundTag();
            JournalFiles.write(pack, broken);
            try {
                reopened.write(key(1025), other);
                h.fail("corrupt pack overwritten");
            } catch (IOException expected) {
                h.assertTrue(JournalFiles.read(pack).equals(broken), "damaged evidence lost");
            }
            h.succeed();
        } finally {
            Files.deleteIfExists(single);
            Files.deleteIfExists(pack);
            Files.deleteIfExists(dir);
        }
    }
}
