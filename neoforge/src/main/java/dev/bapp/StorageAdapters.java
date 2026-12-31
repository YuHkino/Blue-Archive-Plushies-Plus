package dev.bapp;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Optional, read-only extensions for auxiliary slots not exposed by the unsided capability.
 * Register once during common setup. Never load chunks or expose an entire virtual network. Return
 * only extra slots, not a mirror of vanilla inventory. Throw if a required view is unavailable.
 */
public final class StorageAdapters {
    private StorageAdapters() {}

    public interface Adapter {
        default IItemHandler item(ItemStack stack) {
            return null;
        }

        default IItemHandler entity(Entity entity) {
            return null;
        }

        default IItemHandler block(BlockEntity entity) {
            return null;
        }
    }

    private static final CopyOnWriteArrayList<Adapter> adapters = new CopyOnWriteArrayList<>();

    public static AutoCloseable register(Adapter adapter) {
        if (!adapters.addIfAbsent(Objects.requireNonNull(adapter))) {
            throw new IllegalArgumentException("Already registered");
        }
        return () -> adapters.remove(adapter);
    }

    static ItemStack probe(StorageProbe probe, Function<Adapter, IItemHandler> view, int depth) {
        for (var adapter : adapters) {
            var found = probe.read(() -> probe.handler(view.apply(adapter), depth));
            if (!found.isEmpty() || probe.exhausted()) {
                return found;
            }
        }
        return ItemStack.EMPTY;
    }
}
