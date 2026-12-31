package dev.bapp;

import static dev.bapp.CompanionLocate.*;
import static dev.bapp.CompanionSearch.RADIUS;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * World probes for one short-lived session. Cached coordinates are revalidated on every refresh.
 */
final class LocateScan {
    private final List<Marker> blocks = new ArrayList<>();
    private long nextScan;

    private Marker block(CompanionSearch search, BlockEntity entry) {
        var stack = search.find(entry);
        if (stack.isEmpty()) {
            return null;
        }
        int kind = entry instanceof PlushEntity ? PLACED : CONTAINER;
        return new Marker(kind, 0, entry.getBlockPos(), Companions.role(stack));
    }

    private void blocks(CompanionSearch search, ServerPlayer player, long now) {
        var level = player.serverLevel();
        blocks.removeIf(
                m ->
                        !m.pos().closerToCenterThan(player.position(), RADIUS)
                                || !level.hasChunkAt(m.pos())
                                || !m.equals(block(search, level.getBlockEntity(m.pos()))));
        if (!blocks.isEmpty() || now < nextScan) {
            return;
        }
        nextScan = now + 20;
        CompanionSearch.blocks(
                level,
                player.blockPosition(),
                RADIUS,
                entry -> {
                    if (!entry.getBlockPos().closerToCenterThan(player.position(), RADIUS)) {
                        return false;
                    }
                    Marker marker = block(search, entry);
                    if (marker != null) {
                        blocks.add(marker);
                    }
                    return blocks.size() >= 64;
                });
    }

    List<Marker> nearby(CompanionSearch search, ServerPlayer player, long now) {
        var markers = new ArrayList<Marker>();
        ServerLevel level = player.serverLevel();
        for (var other : level.players()) {
            if (other == player
                    || !other.isAlive()
                    || other.isSpectator()
                    || !other.closerThan(player, RADIUS)) {
                continue;
            }
            var stack = search.find(other.getInventory());
            if (!stack.isEmpty()) {
                markers.add(
                        new Marker(
                                HELD,
                                other.getId(),
                                other.blockPosition(),
                                Companions.role(stack)));
            }
        }
        for (var entity :
                level.getEntities(
                        player,
                        player.getBoundingBox().inflate(RADIUS),
                        e ->
                                (e instanceof ItemEntity
                                                || e instanceof ItemFrame
                                                || e
                                                                instanceof
                                                                net.minecraft.world.entity
                                                                        .LivingEntity
                                                        && !(e instanceof ServerPlayer))
                                        && e.closerThan(player, RADIUS))) {
            var item = search.find(entity);
            if (!item.isEmpty()) {
                markers.add(
                        new Marker(
                                entity instanceof ItemFrame
                                        ? FRAME
                                        : entity instanceof ItemEntity ? DROP : MOB,
                                entity.getId(),
                                entity.blockPosition(),
                                Companions.role(item)));
            }
        }
        if (markers.isEmpty()) {
            blocks(search, player, now);
            markers.addAll(blocks);
        }
        markers.sort(Comparator.comparingDouble(m -> m.pos().distToCenterSqr(player.position())));
        return markers;
    }
}
