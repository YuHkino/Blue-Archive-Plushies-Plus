package dev.bapp;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Admin-selected evidence only. Never guess a winner from slot order or reissue a simply missing serial. */
final class CustodyRepair {
    private CustodyRepair() {}

    private static boolean eligible(Player player,CompanionLedger ledger,UUID serial) {
        String id=serial.toString();
        return player.isAlive() && !player.isSpectator() && !ledger.retired(id)
                && ledger.safety.blocked(id) && ledger.presence.partialCount()==0 && !ledger.presence.offline(id)
                && !ledger.presence.anchored((ServerLevel)player.level(),serial);
    }

    static boolean reconcile(Player player,UUID serial) {
        var level=(ServerLevel)player.level();
        var ledger=CompanionLedger.get(level);
        String id=serial.toString();
        if(!eligible(player,ledger,serial)) return false;
        if(ledger.reserved(id) && !ledger.safety.reason(id).equals("death_custody"))
            return acknowledgeParcel(player,ledger,serial);
        var chosen=player.getOffhandItem();
        if(!(chosen.getItem() instanceof PlushItem) || chosen.getCount()!=1 || !serial.equals(Companions.id(chosen))
                || Companions.generation(chosen)<ledger.generation(id) || !ledger.registry.compatible(chosen)
                || Companions.holder(chosen)!=null && !player.getUUID().equals(Companions.holder(chosen))) return false;
        if(!unique(player,serial)) return false;
        boolean death=ledger.safety.reason(id).equals("death_custody");
        if(ledger.reserved(id) && (!death || ledger.desk.occupied(id)
                || !ledger.returns.identicalDeath(player,chosen,false))) return false;

        var snapshot=(CompoundTag)chosen.save(player.registryAccess());
        String reason=ledger.safety.reason(id);
        ledger.safety.release(id);
        if(!ledger.journal.begin(id,"reconcile",player.getUUID(),snapshot)) {
            ledger.safety.hold(id,reason);
            return false;
        }
        if(death) ledger.returns.identicalDeath(player,chosen,true);
        ledger.reconcileGeneration(id,Companions.generation(chosen));
        ledger.registry.observe(chosen);
        ledger.desk.acquired(chosen);
        ledger.journal.commit(id,player);
        return true;
    }

    private static boolean acknowledgeParcel(Player player,CompanionLedger ledger,UUID serial) {
        String id=serial.toString();
        String reason=ledger.safety.reason(id);
        if(!Set.of("journal_mismatch","journal_missing","player_rollback").contains(reason)
                || ledger.returns.contains(id)==ledger.desk.occupied(id)) return false;
        var parcel=ledger.desk.occupied(id)?ledger.desk.stored(player,id):ledger.returns.stored(player,id);
        if(parcel.getCount()!=1 || !(parcel.getItem() instanceof PlushItem) || !serial.equals(Companions.id(parcel))
                || !ledger.registry.compatible(parcel) || !Companions.current(parcel,(ServerLevel)player.level())
                || Companions.holder(parcel)!=null && !player.getUUID().equals(Companions.holder(parcel))
                || CompanionSearch.unsafeToRestore(player,serial)) return false;
        var search=new CompanionSearch((ServerLevel)player.level(),serial);
        if(search.near(player.blockPosition(),CompanionSearch.RADIUS) || search.probe.incomplete()) return false;
        var snapshot=(CompoundTag)parcel.save(player.registryAccess());
        ledger.safety.release(id);
        if(!ledger.journal.begin(id,"acknowledge",player.getUUID(),snapshot)) {
            ledger.safety.hold(id,reason);
            return false;
        }
        ledger.journal.commit(id,null);
        return true;
    }

    private static boolean unique(Player player,UUID serial) {
        var level=(ServerLevel)player.level();
        var actors=CompanionSearch.onlinePlayers(level);
        actors.add(player);
        for(var actor:actors) {
            var probe=new StorageProbe(stack->serial.equals(Companions.id(stack)));
            var inv=actor.getInventory();
            for(int i=0;i<inv.getContainerSize();i++) {
                if(actor==player && i==net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND) continue;
                if(!probe.item(inv.getItem(i)).isEmpty()) return false;
            }
            if(!StorageAdapters.probe(probe,a->a.entity(actor),0).isEmpty()) return false;
            if(!probe.container(actor.getEnderChestInventory()).isEmpty()
                    || CompanionSearch.menu(actor,probe)
                    || probe.incomplete()) return false;
        }
        var search=new CompanionSearch(level,serial);
        return !search.near(player.blockPosition(),CompanionSearch.RADIUS) && !search.probe.incomplete();
    }

    static boolean salvage(Player player,UUID serial) {
        var ledger=CompanionLedger.get((ServerLevel)player.level());
        String id=serial.toString();
        String reason=ledger.safety.reason(id);
        if(!eligible(player,ledger,serial) || ledger.reserved(id)
                || !(reason.equals("journal_mismatch") || reason.equals("player_rollback"))) return false;
        var intent=ledger.journal.evidence(id);
        if(!intent.hasUUID("owner") || !intent.getUUID("owner").equals(player.getUUID())
                || !intent.contains("item")) return false;
        boolean after=intent.contains("after") && ledger.journal.applied(id,intent);
        if(intent.getLong(after?"afterGeneration":"generation")!=ledger.generation(id)) return false;
        var stack=ItemStack.parseOptional(player.registryAccess(),intent.getCompound(after?"after":"item"));
        if(!serial.equals(Companions.id(stack)) || !ledger.registry.compatible(stack)
                || Companions.holder(stack)!=null && !player.getUUID().equals(Companions.holder(stack))) return false;
        ledger.safety.release(id);
        if(ledger.desk.salvage(player,stack)) return true;
        ledger.safety.hold(id,reason);
        return false;
    }
}
