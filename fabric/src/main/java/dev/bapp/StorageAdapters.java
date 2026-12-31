package dev.bapp;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Fabric locator extensions. Return only local, readable extra slots. Check the viewer's permission
 * first. Never load chunks, generate loot or enumerate a virtual network.
 */
public final class StorageAdapters {
    private StorageAdapters() {}

    public interface Adapter {
        default Container item(Player viewer, ItemStack stack) {
            return null;
        }

        default Container entity(Player viewer, Entity entity) {
            return null;
        }

        default Container block(Player viewer, BlockEntity entity) {
            return null;
        }
    }

    static final CopyOnWriteArrayList<Adapter> adapters = new CopyOnWriteArrayList<>();

    public static AutoCloseable register(Adapter adapter) {
        if (!adapters.addIfAbsent(Objects.requireNonNull(adapter))) {
            throw new IllegalArgumentException("Already registered");
        }
        return () -> adapters.remove(adapter);
    }
}
