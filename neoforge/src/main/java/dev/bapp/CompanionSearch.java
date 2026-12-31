package dev.bapp;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Read-only probes shared by loss checks and the bounded locator. Never unpack loot or request
 * chunks.
 */
final class CompanionSearch {
    static final int RADIUS = 64;
    private final UUID serial;
    final StorageProbe probe;
    private final ServerLevel level;

    CompanionSearch(ServerLevel level, UUID serial) {
        this(level, serial, 16384);
    }

    private CompanionSearch(ServerLevel level, UUID serial, int budget) {
        probe = new StorageProbe(this::direct, budget);
        this.level = level;
        this.serial = serial;
    }

    ItemStack find(ItemStack stack) {
        return probe.item(stack);
    }

    static ItemStack visit(ItemStack stack, Predicate<ItemStack> test) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (test.test(stack)) {
            return stack;
        }
        var box = stack.get(DataComponents.CONTAINER);
        if (box != null) {
            for (var item : box.nonEmptyItems()) {
                if (test.test(item)) {
                    return item;
                }
            }
        }
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            for (var item : bundle.items()) {
                if (test.test(item)) {
                    return item;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    boolean direct(ItemStack stack) {
        return stack.getItem() instanceof PlushItem && serial.equals(Companions.id(stack));
    }

    private static boolean unopened(Container container) {
        return container instanceof RandomizableContainer loot && loot.getLootTable() != null
                || container instanceof ContainerEntity cart && cart.getLootTable() != null;
    }

    ItemStack find(Container container) {
        if (unopened(container)) {
            return ItemStack.EMPTY;
        }
        return probe.container(container);
    }

    ItemStack find(BlockEntity block) {
        if (block instanceof PlushEntity plush) {
            if (plush.unreadable()) {
                probe.unknown();
            }
            return serial.equals(plush.serial()) ? find(plush.takeCopy()) : ItemStack.EMPTY;
        }
        if (block instanceof Container container) {
            if (unopened(container)) {
                return ItemStack.EMPTY;
            }
            var result = find(container);
            var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(block.getType());
            if (!result.isEmpty()) {
                return result;
            }
            if (key != null && key.getNamespace().equals("minecraft")) {
                return StorageAdapters.probe(probe, a -> a.block(block), 0);
            }
        }
        return probe.block(block);
    }

    ItemStack find(Entity entity) {
        if (entity instanceof ItemEntity drop) {
            return find(drop.getItem());
        }
        if (entity instanceof ItemFrame frame) {
            return find(frame.getItem());
        }
        if (entity instanceof Container container) {
            if (unopened(container)) {
                return ItemStack.EMPTY;
            }
            var found = find(container);
            if (!found.isEmpty()) {
                return found;
            }
        }
        if (entity instanceof LivingEntity living) {
            for (var stack : living.getAllSlots()) {
                var item = find(stack);
                if (!item.isEmpty()) {
                    return item;
                }
            }
            if (living instanceof InventoryCarrier carrier) {
                var item = find(carrier.getInventory());
                if (!item.isEmpty()) {
                    return item;
                }
            }
        }
        return probe.entity(entity);
    }

    static boolean menu(Player player, StorageProbe probe) {
        if (!probe.item(player.containerMenu.getCarried()).isEmpty()) {
            return true;
        }
        if (player.containerMenu instanceof SewingMenu sewing
                && !probe.item(sewing.doll()).isEmpty()) {
            return true;
        }
        // Includes crafting inputs and other open workstations, without reading unopened random
        // loot.
        for (var slot : player.containerMenu.slots) {
            if (probe.exhausted()) {
                break;
            }
            if (slot.container == player.getInventory()) {
                continue;
            }
            if (!probe.read(
                            () ->
                                    unopened(slot.container)
                                            ? ItemStack.EMPTY
                                            : probe.item(slot.getItem()))
                    .isEmpty()) {
                return true;
            }
        }
        return false;
    }

    boolean player(Player player) {
        return !find(player.getInventory()).isEmpty()
                || !find(player.getEnderChestInventory()).isEmpty()
                || menu(player, probe)
                || !probe.entity(player).isEmpty();
    }

    static Set<Player> onlinePlayers(ServerLevel level) {
        // End credits temporarily remove the player from the level, not from the server player
        // list.
        var players = new LinkedHashSet<Player>(level.getServer().getPlayerList().getPlayers());
        for (var world : level.getServer().getAllLevels()) {
            players.addAll(world.players());
        }
        return players;
    }

    boolean online() {
        for (var player : onlinePlayers(level)) {
            if (player(player)) {
                return true;
            }
        }
        return false;
    }

    // Per-operation ceiling as well as per-handler limits. Recheck the actor first.
    static StorageProbe.Result custody(Player actor, UUID serial, boolean skipActor) {
        var level = (ServerLevel) actor.level();
        int remaining = 131072;
        var players = new LinkedHashSet<Player>();
        players.add(actor);
        players.addAll(onlinePlayers(level));
        boolean unknown = false;
        for (var player : players) {
            if (skipActor && actor == player) {
                continue;
            }
            if (remaining <= 0) {
                return StorageProbe.Result.UNKNOWN;
            }
            var search = new CompanionSearch(level, serial, remaining);
            var result = search.probe.result(search.player(player));
            if (result == StorageProbe.Result.FOUND) {
                return result;
            }
            if (result == StorageProbe.Result.UNKNOWN) {
                unknown = true;
            }
            remaining -= search.probe.used();
        }
        return unknown ? StorageProbe.Result.UNKNOWN : StorageProbe.Result.ABSENT;
    }

    static boolean unsafeToRestore(Player actor, UUID serial) {
        return custody(actor, serial, false) != StorageProbe.Result.ABSENT;
    }

    static boolean carried(Player actor, String id) {
        return unsafeToRestore(actor, UUID.fromString(id));
    }

    static boolean transferred(ServerLevel level, String id, BlockPos center) {
        var search = new CompanionSearch(level, UUID.fromString(id));
        return search.online() || search.near(center, 2);
    }

    boolean near(BlockPos center, int radius) {
        var area = new AABB(center).inflate(radius);
        if (!level.getEntities(
                        (Entity) null,
                        area,
                        e -> !e.isRemoved() && !(e instanceof Player) && !find(e).isEmpty())
                .isEmpty()) {
            return true;
        }
        return blocks(
                level,
                center,
                radius,
                b -> area.contains(b.getBlockPos().getCenter()) && !find(b).isEmpty());
    }

    /** Stop at the first accepted block, allowing callers to cap their own result count. */
    static boolean blocks(
            ServerLevel level, BlockPos center, int radius, Predicate<BlockEntity> visit) {
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entry : chunk.getBlockEntities().values()) {
                    if (!entry.isRemoved() && visit.test(entry)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
