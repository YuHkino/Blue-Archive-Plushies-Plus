package dev.bapp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/** Initial discovery is explicit. A tracking session can only shrink, never rescan the area. */
final class PartnerLocator {
    private static final int SEARCH_RADIUS = 64;
    private static final int WATCH_TICKS = 60 * 20;
    private static final int SEARCH_BUDGET = 16384;
    private static final int REFRESH_BUDGET = 4096;

    private record Watch(
            UUID id, ServerLevel world, long start, List<TabletMarker.Target> targets) {}

    private static final Map<ServerPlayer, Watch> watches = new HashMap<>();
    private static final Map<ServerPlayer, Long> last = new WeakHashMap<>();

    static void init() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(
                (PlayerEvent.PlayerLoggedOutEvent event) -> {
                    var p = event.getEntity();
                    watches.remove(p);
                    last.remove(p);
                });
        bus.addListener(
                (ServerStoppedEvent event) -> {
                    watches.clear();
                    last.clear();
                });
        bus.addListener(
                (TickEvent.ServerTickEvent.Post event) -> {
                    if (!watches.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
                        watches.entrySet()
                                .removeIf(entry -> !refresh(entry.getKey(), entry.getValue()));
                    }
                });
    }

    private static boolean refresh(ServerPlayer player, Watch watch) {
        var world = watch.world;
        var ledger = PartnerLedger.get(world);
        if (player.serverLevel() != world
                || !player.isAlive()
                || player.isSpectator()
                || world.getGameTime() - watch.start >= WATCH_TICKS
                || !owns(player, ledger, watch.id)
                || ledger.parcels.contains(watch.id.toString())) {
            send(player, watch.id, List.of());
            return false;
        }
        var scan = new Scan(ledger, watch.id, REFRESH_BUDGET);
        var remaining = new ArrayList<TabletMarker.Target>();
        for (var target : watch.targets) {
            if (target.entity() < 0) {
                var pos = target.pos();
                if (pos.closerToCenterThan(player.position(), SEARCH_RADIUS)
                        && world.hasChunkAt(pos)
                        && scan.block(world.getBlockEntity(pos))) {
                    remaining.add(target);
                }
            } else {
                Entity e = world.getEntity(target.entity());
                if (e != null
                        && e.isAlive()
                        && e.distanceToSqr(player) <= SEARCH_RADIUS * SEARCH_RADIUS
                        && scan.entity(e) != null) {
                    remaining.add(new TabletMarker.Target(e.blockPosition(), e.getId()));
                }
            }
        }
        watch.targets.clear();
        watch.targets.addAll(remaining);
        send(player, watch.id, remaining);
        return !remaining.isEmpty();
    }

    private static void send(ServerPlayer p, UUID id, List<TabletMarker.Target> points) {
        if (p.connection != null) {
            TabletNetwork.send(p, new TabletMarker(p.level().dimension().location(), id, points));
        }
    }

    private static Component status(String key, String detail) {
        return PartnerCommands.text("locate.state." + key).append(detail);
    }

    private static boolean owns(Player p, PartnerLedger ledger, UUID id) {
        return ledger.contains(id) && p.getUUID().equals(ledger.identity(id).getUUID("owner"));
    }

    static Component find(ServerPlayer p, UUID id) {
        var world = p.serverLevel();
        var ledger = PartnerLedger.get(world);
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
        var scan = new Scan(ledger, id, SEARCH_BUDGET);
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
        var points = new ArrayList<TabletMarker.Target>();
        String state = "missing";
        if (ledger.placed(id)) {
            var anchor = ledger.anchor(id);
            var pos = BlockPos.of(anchor.getLong("pos"));
            if (world.dimension().location().toString().equals(anchor.getString("dimension"))
                    && pos.closerToCenterThan(p.position(), SEARCH_RADIUS)
                    && world.hasChunkAt(pos)
                    && scan.block(world.getBlockEntity(pos))) {
                points.add(new TabletMarker.Target(pos, -1));
                state = "placed";
            }
        }
        for (var e :
                world.getEntities(
                        p,
                        p.getBoundingBox().inflate(SEARCH_RADIUS),
                        e ->
                                e.distanceToSqr(p) <= SEARCH_RADIUS * SEARCH_RADIUS
                                        && (e instanceof ItemEntity
                                                || e instanceof ItemFrame
                                                || e instanceof LivingEntity))) {
            if (points.size() >= TabletMarker.MAX || scan.remaining <= 0) {
                break;
            }
            String kind = scan.entity(e);
            if (kind != null) {
                points.add(new TabletMarker.Target(e.blockPosition(), e.getId()));
                state = kind;
            }
        }
        if (points.isEmpty()) {
            var pos = scan.container(world, p);
            if (pos == null) {
                return status("missing", "");
            }
            state = "container";
            points.add(new TabletMarker.Target(pos, -1));
        }
        send(p, id, points);
        watches.put(p, new Watch(id, world, now, points));
        return status(
                points.size() > 1 ? "conflict" : state,
                " · " + points.getFirst().pos().toShortString());
    }

    static final class Scan {
        private final PartnerLedger ledger;
        private final UUID id;
        private int remaining;

        Scan(PartnerLedger ledger, UUID id, int budget) {

            this.ledger = ledger;
            this.id = id;
            remaining = budget;
        }

        boolean item(ItemStack stack, int depth) {
            if (remaining-- <= 0 || stack.isEmpty()) {
                return false;
            }
            if (stack.getItem() instanceof PlushItem) {
                return id.equals(Partners.id(stack)) && ledger.matches(stack);
            }
            if (depth >= 3
                    || stack.has(DataComponents.CONTAINER_LOOT)
                    || stack.has(DataComponents.LOCK)) {
                return false;
            }
            // Stop traversing child slots when the shared budget runs out. The
            // negative sentinel distinguishes early termination from a real match.
            var probe =
                    new StorageProbe(
                            child -> {
                                if (remaining <= 0) {
                                    remaining = -1;
                                    return true;
                                }
                                return item(child, depth + 1);
                            });
            return !probe.item(stack).isEmpty() && remaining >= 0;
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
            return null;
        }

        boolean block(BlockEntity be) {
            if (be == null || be.isRemoved()) {
                return false;
            }
            if (be instanceof PlushEntity doll) {
                return doll.validPlacement() && item(doll.copy(), 0);
            }
            if (!(be instanceof BaseContainerBlockEntity box)) {
                return false;
            }
            if (box instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null
                    || !box.lockKey.unlocksWith(ItemStack.EMPTY)) {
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
                    && slot(box) >= 0;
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
                            if (be.getBlockPos().closerToCenterThan(p.position(), SEARCH_RADIUS)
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
