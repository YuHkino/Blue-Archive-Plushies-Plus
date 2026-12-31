package dev.bapp;

import java.io.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class PerfTests {
    static final String phase = System.getProperty("bapp.phase");

    static void log(String s) {
        com.mojang.logging.LogUtils.getLogger().info("PERF {} {}", phase, s);
    }

    static void stats(String name, long[] ns) {
        Arrays.sort(ns);
        log(
                name
                        + " n="
                        + ns.length
                        + " us p50/p95/p99/max="
                        + ns[(ns.length - 1) / 2] / 1000
                        + "/"
                        + ns[(ns.length * 95 - 1) / 100] / 1000
                        + "/"
                        + ns[(ns.length * 99 - 1) / 100] / 1000
                        + "/"
                        + ns[ns.length - 1] / 1000
                        + " over50ms="
                        + Arrays.stream(ns).filter(v -> v > 50_000_000).count());
    }

    @GameTest(template = "empty")
    public static void measure(GameTestHelper h) throws Exception {
        log(Runtime.version() + " maxHeap=" + Runtime.getRuntime().maxMemory());
        switch (phase) {
            case "disk", "latency" -> disk(h);
            case "growth" -> growth(h);
            case "memory" -> memory(h);
            default -> throw new IllegalArgumentException(phase);
        }
        h.succeed();
    }

    private static final long[] marks = new long[5];
    private static Thread measured;

    static void mark(int step) {
        if (Thread.currentThread() == measured) {
            marks[step] = System.nanoTime();
        }
    }

    static void collect(long[][] stages, int i, long start, long elapsed) {
        long prior = start;
        for (int j = 0; j < marks.length; j++) {
            if (marks[j] < prior || marks[j] > start + elapsed) {
                throw new IllegalStateException("Missing journal stage " + j);
            }
            stages[j][i] = marks[j] - prior;
            prior = marks[j];
        }
        stages[5][i] = start + elapsed - prior;
        stages[6][i] = elapsed - stages[2][i];
    }

    static void disk(GameTestHelper h) throws InterruptedException {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(h.getLevel());
        boolean trace = phase.equals("latency");
        if (trace) {
            measured = Thread.currentThread();
        }
        for (int n : trace ? new int[] {32, 256, 100} : new int[] {32, 256, 256}) {
            long[][] stages = new long[7][2 * n];
            boolean spaced = trace && n == 100;
            long[] send = new long[n], claim = new long[n];
            for (int i = 0; i < n; i++) {
                var item = new ItemStack(Bapp.PLUSHIES.get("hina").get());
                Companions.sewn(a, item);
                a.setItemInHand(InteractionHand.OFF_HAND, item);
                a.getInventory().setItem(2, new ItemStack(Bapp.GIFT.get()));
                var key = ServiceDesk.key(item);
                if (spaced) {
                    Thread.sleep(100);
                }
                long t = System.nanoTime();
                boolean ok = ledger.desk.send(a, b, "perf", 0, key);
                send[i] = System.nanoTime() - t;
                if (trace) {
                    collect(stages, 2 * i, t, send[i]);
                }
                h.assertTrue(ok, "send " + i);
                var ticket = ledger.desk.snapshot(b).getFirst().getString("ticket");
                if (spaced) {
                    Thread.sleep(100);
                }
                t = System.nanoTime();
                ok = ledger.desk.handle(b, ticket, "claim");
                claim[i] = System.nanoTime() - t;
                if (trace) {
                    collect(stages, 2 * i + 1, t, claim[i]);
                }
                h.assertTrue(
                        ok && key.equals(ServiceDesk.key(b.getInventory().getItem(0))),
                        "claim " + i);
                b.getInventory().setItem(0, ItemStack.EMPTY);
            }
            stats("send", send);
            stats("claim", claim);
            if (trace) {
                String[] names = {
                    "pre", "write", "force", "verify", "replace", "post", "excludingForce"
                };
                int slow = 0, dominated = 0;
                for (int k = 0; k < 2 * n; k++) {
                    long total = stages[2][k] + stages[6][k];
                    if (total > 50_000_000) {
                        slow++;
                        if (stages[2][k] * 2 > total) {
                            dominated++;
                        }
                    }
                }
                log("spaced=" + spaced + " slow=" + slow + " forceMajority=" + dominated);
                for (int j = 0; j < names.length; j++) {
                    stats(names[j], stages[j]);
                }
            }
            h.assertTrue(ledger.journal.audit() == 0, "journal");
        }
        measured = null;
    }

    static void growth(GameTestHelper h) throws Exception {
        for (int size : new int[] {100, 1000, 5000, 10000}) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var all = Companions.records(player);
            for (int i = 0; i < size; i++) {
                var item = new net.minecraft.world.item.ItemStack(Bapp.PLUSHIES.get("hina").get());
                Companions.adopt(player, item);
                var row = all.getCompound(ServiceDesk.key(item));
                row.putString("role", "hina");
                row.putLong("seen", i);
            }
            log("profiles=" + size + " gzip=" + gzip(all));
            long[] first = new long[100], next = new long[100];
            for (int i = -10; i < first.length; i++) {
                long t = System.nanoTime();
                var one = Companions.page(player, 0);
                long u = System.nanoTime();
                var two = Companions.page(player, 64);
                long end = System.nanoTime();
                h.assertTrue(
                        one.rows().size() == 64 && two.rows().size() == Math.min(64, size - 64),
                        "page");
                if (i >= 0) {
                    first[i] = u - t;
                    next[i] = end - u;
                }
            }
            stats("first" + size, first);
            stats("next" + size, next);
        }
        var registries = h.getLevel().registryAccess();
        for (int size : new int[] {10000, 50000}) {
            var data = world(h, size);
            log("ledger=" + size + " gzip=" + gzip(data));
            long[] save = new long[20], load = new long[20];
            for (int i = -2; i < save.length; i++) {
                long t = System.nanoTime();
                var ledger = new CompanionLedger(data);
                long u = System.nanoTime();
                var copy = ledger.save(new CompoundTag(), registries);
                long end = System.nanoTime();
                h.assertTrue(
                        ledger.registry.size() == size
                                && copy.getCompound("receipts").size() == size,
                        "ledger");
                if (i >= 0) {
                    load[i] = u - t;
                    save[i] = end - u;
                }
            }
            stats("load" + size, load);
            stats("save" + size, save);
        }
    }

    static int gzip(CompoundTag data) throws IOException {
        var stream = new ByteArrayOutputStream();
        NbtIo.writeCompressed(data, stream);
        return stream.size();
    }

    static CompoundTag world(GameTestHelper h, int size) {
        var random = new Random(42);
        var root = new CompanionLedger().save(new CompoundTag(), h.getLevel().registryAccess());
        var identities = new CompoundTag();
        var receipts = new CompoundTag();
        for (int i = 0; i < size; i++) {
            String id = new UUID(random.nextLong(), random.nextLong()).toString();
            var owner = new UUID(1, i / 10);
            var entry = Companions.child(identities, id);
            entry.putUUID("owner", owner);
            entry.putString("role", "hina");
            var receipt = Companions.child(receipts, id);
            receipt.putUUID("player", owner);
            receipt.putString("token", new UUID(random.nextLong(), random.nextLong()).toString());
        }
        root.put("identities", identities);
        root.put("receipts", receipts);
        return root;
    }

    private static volatile Object retained;

    static long heap() {
        long[] used = new long[3];
        for (int i = 0; i < used.length; i++) {
            System.gc();
            used[i] =
                    java.lang.management.ManagementFactory.getMemoryMXBean()
                            .getHeapMemoryUsage()
                            .getUsed();
        }
        Arrays.sort(used);
        return used[1];
    }

    static void memory(GameTestHelper h) {
        retained = new CompanionLedger(world(h, 1000));
        heap();
        retained = null;
        for (int n : new int[] {10000, 50000}) {
            long baseline = heap();
            retained = new CompanionLedger(world(h, n));
            long live = heap();
            retained = null;
            long after = heap();
            log("world=" + n + " before=" + baseline + " live=" + live + " released=" + after);
        }
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var records = Companions.records(player);
        var bean =
                (com.sun.management.ThreadMXBean)
                        java.lang.management.ManagementFactory.getThreadMXBean();
        for (int size : new int[] {100, 1000, 5000, 10000}) {
            long before = heap();
            for (int i = records.size(); i < size; i++) {
                var item = new ItemStack(Bapp.PLUSHIES.get("hina").get());
                h.assertTrue(Companions.adopt(player, item), "registration");
                records.getCompound(ServiceDesk.key(item)).putLong("seen", i);
            }
            for (int i = 0; i < 10; i++) {
                Companions.page(player, 0);
            }
            long live = heap();
            long start = bean.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 50; i++) {
                Companions.page(player, 0);
            }
            long first = bean.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 50; i++) {
                Companions.page(player, 64);
            }
            long next = bean.getCurrentThreadAllocatedBytes();
            h.assertTrue(records.size() == size, "profiles");
            log(
                    "profiles="
                            + size
                            + " before="
                            + before
                            + " live="
                            + live
                            + " post100="
                            + heap()
                            + " firstAlloc="
                            + (first - start) / 50
                            + " nextAlloc="
                            + (next - first) / 50);
        }
    }
}
