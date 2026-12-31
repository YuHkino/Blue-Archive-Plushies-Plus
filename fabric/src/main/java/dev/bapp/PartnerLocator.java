package dev.bapp;

import dev.bapp.mixin.ContainerLock;
import java.util.*;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;

/** Initial discovery is explicit. A tracking session can only shrink, never rescan the area. */
final class PartnerLocator {
    private record Watch(UUID id, ServerLevel world, long start, List<Marker.Target> targets) {}

    private static final Map<ServerPlayer, Watch> watches = new HashMap<>();
    private static final Map<ServerPlayer, Long> last = new WeakHashMap<>();

    static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    watches.remove(handler.player);
                    last.remove(handler.player);
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> {
                    watches.clear();
                    last.clear();
                });
        ServerTickEvents.END_SERVER_TICK.register(
                server -> {
                    if (watches.isEmpty() || server.getTickCount() % 20 != 0) {
                        return;
                    }
                    watches.entrySet()
                            .removeIf(entry -> !refresh(entry.getKey(), entry.getValue()));
                });
    }

    private static boolean refresh(ServerPlayer player, Watch watch) {
        var world = watch.world;
        var ledger = FabricLedger.get(world);
        if (player.serverLevel() != world
                || !player.isAlive()
                || player.isSpectator()
                || world.getGameTime() - watch.start >= 1200
                || !owns(player, ledger, watch.id)
                || ledger.parcels.contains(watch.id.toString())) {
            send(player, watch.id, List.of());
            return false;
        }
        var scan = new Scan(ledger, watch.id, 4096, player);
        var remaining = new ArrayList<Marker.Target>();
        for (var target : watch.targets) {
            if (target.entity() < 0) {
                var pos = target.pos();
                if (pos.closerToCenterThan(player.position(), 64)
                        && world.hasChunkAt(pos)
                        && scan.block(world.getBlockEntity(pos))) {
                    remaining.add(target);
                }
            } else {
                Entity e = world.getEntity(target.entity());
                if (e != null
                        && e.isAlive()
                        && e.distanceToSqr(player) <= 4096
                        && scan.entity(e) != null) {
                    remaining.add(new Marker.Target(e.blockPosition(), e.getId()));
                }
            }
        }
        watch.targets.clear();
        watch.targets.addAll(remaining);
        send(player, watch.id, remaining);
        return !remaining.isEmpty();
    }

    private static void send(ServerPlayer p, UUID id, List<Marker.Target> points) {
        if (p.connection != null && ServerPlayNetworking.canSend(p, Marker.TYPE)) {
            ServerPlayNetworking.send(p, new Marker(p.level().dimension().location(), id, points));
        }
    }

    private static Component status(String key, String detail) {
        return PartnerCommands.text("locate.state." + key).append(detail);
    }

    private static boolean owns(Player p, FabricLedger ledger, UUID id) {
        return ledger.contains(id) && p.getUUID().equals(ledger.identity(id).getUUID("owner"));
    }

    static Component find(ServerPlayer p, UUID id) {
        var world = p.serverLevel();
        var ledger = FabricLedger.get(world);
        if (!p.isAlive() || p.isSpectator() || !owns(p, ledger, id)) {
            return PartnerCommands.text("bond_test.denied");
        }
        long now = world.getGameTime();
        if (now - last.getOrDefault(p, -20L) < 10) {
            return PartnerCommands.text("album.refresh");
        }
        last.put(p, now);
        watches.remove(p);
        send(p, id, List.of());
        if (ledger.parcels.contains(id.toString())) {
            return status(
                    ledger.automatic.getOrDefault(p.getUUID(), Set.of()).contains(id)
                            ? "returning"
                            : "desk",
                    " · /bapp mail");
        }
        var scan = new Scan(ledger, id, 16384, p);
        int i = scan.slot(p.getInventory());
        if (i >= 0) {
            return status("inventory", " #" + (i + 1));
        }
        if (scan.item(p.containerMenu.getCarried(), 0)) {
            return status("cursor", "");
        }
        i = scan.slot(p.getEnderChestInventory());
        if (i >= 0) {
            return status("ender", " #" + (i + 1));
        }
        var points = new ArrayList<Marker.Target>();
        String state = "missing";
        if (ledger.placed(id)) {
            var anchor = ledger.anchor(id);
            var pos = BlockPos.of(anchor.getLong("pos"));
            if (world.dimension().location().toString().equals(anchor.getString("dimension"))
                    && pos.closerToCenterThan(p.position(), 64)
                    && world.hasChunkAt(pos)
                    && scan.block(world.getBlockEntity(pos))) {
                points.add(new Marker.Target(pos, -1));
                state = "placed";
            }
        }
        for (var e :
                world.getEntities(
                        p,
                        p.getBoundingBox().inflate(64),
                        e ->
                                e.distanceToSqr(p) <= 4096
                                        && (e instanceof ItemEntity
                                                || e instanceof ItemFrame
                                                || e instanceof LivingEntity))) {
            if (points.size() >= Marker.MAX || scan.remaining <= 0) {
                break;
            }
            String kind = scan.entity(e);
            if (kind != null) {
                points.add(new Marker.Target(e.blockPosition(), e.getId()));
                state = kind;
            }
        }
        if (points.isEmpty()) {
            var pos = scan.container(world, p);
            if (pos == null) {
                return status("missing", "");
            }
            state = "container";
            points.add(new Marker.Target(pos, -1));
        }
        send(p, id, points);
        watches.put(p, new Watch(id, world, now, points));
        return status(
                points.size() > 1 ? "conflict" : state,
                " · " + points.getFirst().pos().toShortString());
    }

    static BlockPos container(ServerLevel world, Player p, FabricLedger ledger, UUID id) {
        return owns(p, ledger, id) ? new Scan(ledger, id, 16384, p).container(world, p) : null;
    }

    static final class Scan {
        private final FabricLedger ledger;
        private final UUID id;
        private int remaining;
        private final Player viewer;

        Scan(FabricLedger ledger, UUID id, int budget, Player viewer) {
            this.viewer = viewer;
            this.ledger = ledger;
            this.id = id;
            remaining = budget;
        }

        boolean item(ItemStack stack, int depth) {
            if (remaining-- <= 0 || stack.isEmpty()) {
                return false;
            }
            if (stack.getItem() instanceof PlushItem) {
                return id.equals(FabricPartners.id(stack)) && ledger.matches(stack);
            }
            if (depth >= 3
                    || stack.has(DataComponents.CONTAINER_LOOT)
                    || stack.has(DataComponents.LOCK)) {
                return false;
            }
            var contents = stack.get(DataComponents.CONTAINER);
            if (contents != null) {
                for (var inside : contents.nonEmptyItems()) {
                    if (remaining <= 0) {
                        return false;
                    }
                    if (item(inside, depth + 1)) {
                        return true;
                    }
                }
            }
            var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (bundle != null) {
                for (var inside : bundle.items()) {
                    if (remaining <= 0) {
                        return false;
                    }
                    if (item(inside, depth + 1)) {
                        return true;
                    }
                }
            }
            return !StorageAdapters.adapters.isEmpty()
                    && extra(a -> a.item(viewer, stack), depth + 1);
        }

        private boolean extra(Function<StorageAdapters.Adapter, Container> read, int depth) {
            for (var adapter : StorageAdapters.adapters) {
                if (remaining-- <= 0) {
                    break;
                }
                try {
                    var items = read.apply(adapter);
                    if (items == null) {
                        continue;
                    }
                    int size = Math.min(2048, items.getContainerSize());
                    for (int i = 0; i < size && remaining > 0; i++) {
                        if (item(items.getItem(i), depth)) {
                            return true;
                        }
                    }
                } catch (RuntimeException unavailable) {
                    // One unavailable view must not break a tablet request.
                }
            }
            return false;
        }

        int slot(Container items) {
            int size = Math.min(2048, items.getContainerSize());
            for (int i = 0; i < size && remaining > 0; i++) {
                if (item(items.getItem(i), 0)) {
                    return i;
                }
            }
            return -1;
        }

        String entity(Entity e) {
            if (e instanceof ItemEntity drop && item(drop.getItem(), 0)) {
                return "drop";
            }
            if (e instanceof ItemFrame frame && item(frame.getItem(), 0)) {
                return "frame";
            }
            if (e.isSpectator()) {
                return null;
            }
            if (e instanceof Player p && slot(p.getInventory()) >= 0) {
                return "held";
            }
            if (e instanceof LivingEntity mob) {
                for (var s : mob.getHandSlots()) {
                    if (item(s, 0)) {
                        return "carrier";
                    }
                }
                for (var s : mob.getArmorSlots()) {
                    if (item(s, 0)) {
                        return "carrier";
                    }
                }
            }
            return extra(a -> a.entity(viewer, e), 0) ? "carrier" : null;
        }

        boolean block(BlockEntity be) {
            if (be == null || be.isRemoved()) {
                return false;
            }
            if (be instanceof PlushEntity doll) {
                return doll.validPlacement() && item(doll.copy(), 0);
            }
            if (!(be instanceof BaseContainerBlockEntity box)) {
                return extra(a -> a.block(viewer, be), 0);
            }
            if (box instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null
                    || !((ContainerLock) box).bapp$lock().unlocksWith(ItemStack.EMPTY)) {
                return false;
            }
            var type = box.getType();
            return (type == BlockEntityType.CHEST
                                    || type == BlockEntityType.TRAPPED_CHEST
                                    || type == BlockEntityType.BARREL
                                    || type == BlockEntityType.SHULKER_BOX
                                    || type == BlockEntityType.HOPPER
                                    || type == BlockEntityType.DISPENSER
                                    || type == BlockEntityType.DROPPER)
                            && slot(box) >= 0
                    || extra(a -> a.block(viewer, be), 0);
        }

        BlockPos container(ServerLevel world, Player p) {
            int budget = 512;
            var center = p.chunkPosition();
            for (int r = 0; r <= 4; r++) {
                for (int x = -r; x <= r; x++) {
                    for (int z = -r; z <= r; z++) {
                        if (Math.max(Math.abs(x), Math.abs(z)) != r) {
                            continue;
                        }
                        var chunk = world.getChunkSource().getChunkNow(center.x + x, center.z + z);
                        if (chunk == null) {
                            continue;
                        }
                        for (var be : chunk.getBlockEntities().values()) {
                            if (--budget < 0 || remaining <= 0) {
                                return null;
                            }
                            if (be.getBlockPos().closerToCenterThan(p.position(), 64)
                                    && !(be instanceof PlushEntity)
                                    && block(be)) {
                                return be.getBlockPos();
                            }
                        }
                    }
                }
            }
            return null;
        }
    }
}
