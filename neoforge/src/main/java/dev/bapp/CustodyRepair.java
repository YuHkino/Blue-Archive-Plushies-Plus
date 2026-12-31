package dev.bapp;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/**
 * Admin-selected evidence only. Never guess a winner from slot order or reissue a simply missing
 * serial.
 */
final class CustodyRepair {
    private CustodyRepair() {}

    private static boolean eligible(Player player, CompanionLedger ledger, UUID serial) {
        String id = serial.toString();
        return player.isAlive()
                && !player.isSpectator()
                && ledger.registry.active(id)
                && ledger.safety.blocked(id)
                && !ledger.presence.anchored((ServerLevel) player.level(), serial);
    }

    static boolean reconcile(Player player, UUID serial) {
        var level = (ServerLevel) player.level();
        var ledger = CompanionLedger.get(level);
        String id = serial.toString();
        if (!eligible(player, ledger, serial)) {
            return false;
        }
        if (ledger.reserved(id) && !ledger.safety.reason(id).equals("death_custody")) {
            return acknowledgeParcel(player, ledger, serial);
        }
        var chosen = player.getOffhandItem();
        if (!(chosen.getItem() instanceof PlushItem)
                || chosen.getCount() != 1
                || !serial.equals(Companions.id(chosen))
                || DollKind.of(chosen) != DollKind.NUMBERED
                || !ledger.registry.compatible(chosen)
                || Companions.holder(chosen) != null
                        && !player.getUUID().equals(Companions.holder(chosen))) {
            return false;
        }
        if (!unique(player, serial)) {
            return false;
        }
        boolean death = ledger.safety.reason(id).equals("death_custody");
        if (ledger.reserved(id)
                && (!death
                        || ledger.desk.occupied(id)
                        || !ledger.returns.identicalDeath(player, chosen, false))) {
            return false;
        }

        String reason = ledger.safety.reason(id);
        ledger.safety.release(id);
        if (!ledger.journal.begin(id, "reconcile", player.getUUID())) {
            ledger.safety.hold(id, reason);
            return false;
        }
        if (death) {
            ledger.returns.identicalDeath(player, chosen, true);
        }
        ledger.desk.acquired(chosen);
        ledger.journal.commit(id, player);
        return true;
    }

    private static boolean acknowledgeParcel(Player player, CompanionLedger ledger, UUID serial) {
        String id = serial.toString();
        String reason = ledger.safety.reason(id);
        if (!Set.of("journal_mismatch", "journal_missing", "player_rollback").contains(reason)
                || ledger.returns.contains(id) == ledger.desk.occupied(id)) {
            return false;
        }
        var parcel =
                ledger.desk.occupied(id)
                        ? ledger.desk.stored(player, id)
                        : ledger.returns.stored(player, id);
        if (parcel.getCount() != 1
                || !(parcel.getItem() instanceof PlushItem)
                || !serial.equals(Companions.id(parcel))
                || !ledger.registry.compatible(parcel)
                || Companions.holder(parcel) != null
                        && !player.getUUID().equals(Companions.holder(parcel))
                || CompanionSearch.unsafeToRestore(player, serial)) {
            return false;
        }
        var search = new CompanionSearch((ServerLevel) player.level(), serial);
        if (search.near(player.blockPosition(), CompanionSearch.RADIUS)
                || search.probe.incomplete()) {
            return false;
        }
        ledger.safety.release(id);
        if (!ledger.journal.begin(id, "acknowledge", player.getUUID())) {
            ledger.safety.hold(id, reason);
            return false;
        }
        ledger.journal.commit(id, null);
        return true;
    }

    private static boolean unique(Player player, UUID serial) {
        var level = (ServerLevel) player.level();
        var actors = CompanionSearch.onlinePlayers(level);
        actors.add(player);
        for (var actor : actors) {
            var probe = new StorageProbe(stack -> serial.equals(Companions.id(stack)));
            var inv = actor.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (actor == player && i == Inventory.SLOT_OFFHAND) {
                    continue;
                }
                if (!probe.item(inv.getItem(i)).isEmpty()) {
                    return false;
                }
            }
            if (!StorageAdapters.probe(probe, a -> a.entity(actor), 0).isEmpty()) {
                return false;
            }
            if (!probe.container(actor.getEnderChestInventory()).isEmpty()
                    || CompanionSearch.menu(actor, probe)
                    || probe.incomplete()) {
                return false;
            }
        }
        var search = new CompanionSearch(level, serial);
        return !search.near(player.blockPosition(), CompanionSearch.RADIUS)
                && !search.probe.incomplete();
    }
}
