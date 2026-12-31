package dev.bapp;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Join is cancellable. Confirm actual membership on the server thread, never by a join callback
 * alone.
 */
final class CompanionTransit {
    private record Flight(UUID entity, long deadline) {}

    private final Map<String, Flight> flights = new HashMap<>();
    private final Set<UUID> recheck = new HashSet<>();

    static void tick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (level == null) {
            return;
        }
        var ledger = CompanionLedger.get(level);
        ledger.transit.poll(level, ledger);
    }

    void checkAnchor(UUID serial) {
        if (serial != null) {
            recheck.add(serial);
        }
    }

    void leave(ServerLevel level, ItemEntity drop, CompanionLedger ledger) {
        if (drop.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) {
            return;
        }
        var stack = drop.getItem();
        if (Companions.id(stack) == null || !ledger.registry.matches(stack)) {
            return;
        }
        String id = ServiceDesk.key(stack);
        if (ledger.reserved(id)) {
            return;
        }
        ledger.desk.drops.watch(drop, stack, ServiceDesk.owner(drop));
        ledger.desk.drops.transition(id, drop.getStringUUID(), "transit");
        flights.put(id, new Flight(drop.getUUID(), level.getGameTime() + 40));
    }

    void poll(ServerLevel level, CompanionLedger ledger) {
        if (!recheck.isEmpty()) {
            for (var serial : recheck) {
                ledger.presence.anchored(level, serial);
            }
            recheck.clear();
        }
        if (flights.isEmpty()) {
            return;
        }
        var it = flights.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            String id = entry.getKey();
            var flight = entry.getValue();
            boolean arrived = false;
            for (var world : level.getServer().getAllLevels()) {
                if (world.getEntity(flight.entity) instanceof ItemEntity drop
                        && !drop.isRemoved()
                        && id.equals(ServiceDesk.key(drop.getItem()))
                        && ledger.registry.matches(drop.getItem())) {
                    ledger.desk.drops.watch(drop, drop.getItem(), ServiceDesk.owner(drop));
                    arrived = true;
                    break;
                }
            }
            if (arrived) {
                it.remove();
            } else if (level.getGameTime() >= flight.deadline) {
                // A cancelled destination, pickup, or still-unloaded destination is never proof of
                // destruction.
                ledger.desk.drops.transition(id, flight.entity.toString(), "unknown");
                it.remove();
            }
        }
    }
}
