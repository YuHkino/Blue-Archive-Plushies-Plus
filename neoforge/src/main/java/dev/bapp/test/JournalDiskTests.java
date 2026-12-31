package dev.bapp;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.Util;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class JournalDiskTests {
    private static String key(int i) {
        return new UUID(0, i).toString();
    }

    private static CompoundTag row(int i) {
        var data = new CompoundTag();
        data.putString("id", key(i));
        data.putString("token", new UUID(1, i).toString());
        data.putByteArray("component", new byte[512]);
        return data;
    }

    private static Path temp() throws IOException {
        return Files.createTempDirectory(Path.of(".").toAbsolutePath(), "bapp-disk-");
    }

    @GameTest(template = "empty", timeoutTicks = 24000)
    public static void realDisk(GameTestHelper h) {
        int count = Boolean.getBoolean("bapp.diskStress") ? 10000 : 32;
        var task =
                CompletableFuture.runAsync(
                        () -> {
                            try {
                                stress(count);
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        },
                        Util.ioPool());
        waitFor(h, task);
    }

    private static void waitFor(GameTestHelper h, CompletableFuture<Void> task) {
        // GameTest can run thousands of ticks per second. Bound each poll and use wall time for
        // disk work.
        try {
            task.get(25, TimeUnit.MILLISECONDS);
        } catch (TimeoutException busy) {
            h.runAfterDelay(1, () -> waitFor(h, task));
            return;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        } catch (ExecutionException failed) {
            throw new IllegalStateException(failed.getCause());
        }
        h.succeed();
    }

    private static void stress(int count) throws IOException {
        Path dir = temp();
        var disk = new JournalStore(dir);
        long[] elapsed = new long[count];
        long start = System.nanoTime();
        for (int i = 0; i < count; i++) {
            long now = System.nanoTime();
            disk.write(key(i), row(i));
            elapsed[i] = System.nanoTime() - now;
        }
        long written = System.nanoTime();
        var reboot = new JournalStore(dir);
        var ids = new HashSet<String>();
        reboot.check(
                (id, token) -> {
                    if (!ids.add(id)
                            || !new UUID(1, UUID.fromString(id).getLeastSignificantBits())
                                    .toString()
                                    .equals(token)) {
                        throw new IllegalStateException("Repeated or changed disk receipt " + id);
                    }
                });
        if (ids.size() != count
                || reboot.damaged() != 0
                || reboot.packs() != Math.min(count, 1024)
                || !reboot.read(key(count - 1)).equals(row(count - 1))) {
            throw new IOException("Disk records missing");
        }
        long checked = System.nanoTime();
        Arrays.sort(elapsed);
        com.mojang.logging.LogUtils.getLogger()
                .info(
                        "BAPP diskStress records={} packs={} writeMs={} restartMs={} p50us={} p99us={} maxUs={}",
                        count,
                        reboot.packs(),
                        (written - start) / 1000000,
                        (checked - written) / 1000000,
                        elapsed[count / 2] / 1000,
                        elapsed[count * 99 / 100] / 1000,
                        elapsed[count - 1] / 1000);
        for (int i = 0; i < reboot.packs(); i++) {
            Files.delete(dir.resolve("pack-" + i + ".nbt"));
        }
        Files.delete(dir);
    }

    @GameTest(template = "empty")
    public static void interruptedShardWrite(GameTestHelper h) throws IOException {
        for (String stage : List.of("before_write", "before_force", "before_replace")) {
            var dir = temp();
            var source = dir.resolve("pack-7.nbt");
            var data = row(7);
            new JournalStore(dir).write(key(7), data);
            var replacement = data.copy();
            replacement.putString("token", UUID.randomUUID().toString());
            var failing =
                    new JournalStore(
                            dir,
                            phase -> {
                                if (stage.equals(phase)) {
                                    throw new IOException(stage);
                                }
                            },
                            2048);
            failing.check((id, t) -> {});
            try {
                failing.write(key(7), replacement);
                h.fail("injection not reached " + stage);
            } catch (IOException expected) {
                h.assertTrue(
                        stage.equals(expected.getMessage()) && Files.exists(source),
                        "lost source " + stage);
            }
            var reboot = new JournalStore(dir);
            reboot.check((id, t) -> h.assertTrue(t.equals(data.getString("token")), "torn token"));
            h.assertTrue(reboot.read(key(7)).equals(data), "old intent lost " + stage);
            reboot.write(key(7), replacement);
            h.assertTrue(reboot.read(key(7)).equals(replacement), "retry failed " + stage);
            Files.delete(dir.resolve("pack-7.nbt"));
            Files.delete(dir);
        }
        h.succeed();
    }
}
