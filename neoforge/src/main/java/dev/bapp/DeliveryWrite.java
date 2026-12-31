package dev.bapp;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.*;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;

/** One reserved shard per world. Only detached NBT and the disk store reach the IO pool. */
record DeliveryWrite(
        String id,
        UUID owner,
        int slot,
        CompoundTag entry,
        String token,
        CompletableFuture<JournalFiles.Prepared> work) {
    static DeliveryWrite stage(
            JournalStore store, CompoundTag intent, UUID owner, int slot, CompoundTag entry) {
        String id = intent.getString("id");
        var task =
                CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return store.prepare(id, intent);
                            } catch (IOException e) {
                                throw new CompletionException(e);
                            }
                        },
                        Util.ioPool());
        return new DeliveryWrite(id, owner, slot, entry.copy(), intent.getString("token"), task);
    }

    boolean reserves(String other) {
        return JournalFiles.shard(id) == JournalFiles.shard(other);
    }
}
