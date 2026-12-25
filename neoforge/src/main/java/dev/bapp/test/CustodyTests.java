package dev.bapp;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class CustodyTests {
    private static ItemStack toy() { return new ItemStack(Bapp.PLUSHIES.get("hina").get()); }

    @GameTest(template="empty")
    public static void futureGenerationIsNotTrash(GameTestHelper h) {
        // Updating the real crafting input recomputes recipes for a ServerPlayer.
        var player=h.makeMockServerPlayerInLevel();
        try {
            checkFutureGeneration(h,player);
        } finally {
            h.getLevel().removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    private static void checkFutureGeneration(GameTestHelper h,net.minecraft.server.level.ServerPlayer player) {
        var item=toy();
        Companions.sewn(player,item);
        var serial=Companions.id(item);
        var ledger=CompanionLedger.get(h.getLevel());
        player.setItemInHand(InteractionHand.OFF_HAND,item);
        Companions.setGeneration(item,3);
        var before=item.copy();
        item.getItem().inventoryTick(item,h.getLevel(),player,40,false);
        h.assertTrue(ItemStack.matches(before,item) && !ServiceDesk.permitted(player,item)
                && !Companions.retire(player,serial),"newer generation not quarantined");
        var saved=ledger.save(new CompoundTag(),player.registryAccess());
        h.assertTrue(new CompanionLedger(saved).safety.blocked(serial.toString()),"lost hold on reboot");
        player.getInventory().setItem(2,before.copy());
        h.assertTrue(!CustodyRepair.reconcile(player,serial),"picked a winner automatically");
        player.getInventory().removeItemNoUpdate(2);
        var input=player.inventoryMenu.getSlot(1);
        input.set(before.copy());
        h.assertTrue(!CustodyRepair.reconcile(player,serial),"ignored a second copy in crafting input");
        input.set(ItemStack.EMPTY);
        h.assertTrue(CustodyRepair.reconcile(player,serial) && ledger.generation(serial.toString())==3
                && ServiceDesk.permitted(player,item),"operator could not reconcile verified item");
    }

    @GameTest(template="empty")
    public static void detectTornCustodySave(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var item=toy();
        var level=h.getLevel();
        var ledger=CompanionLedger.get(level);
        Companions.adopt(p,item);
        var id=ServiceDesk.key(item);
        p.setItemInHand(InteractionHand.OFF_HAND,item);
        p.getInventory().setItem(1,new ItemStack(Bapp.GIFT.get()));
        h.assertTrue(ledger.journal.evidence(id).isEmpty(),"unnecessary first registration write");
        h.assertTrue(ledger.desk.send(p,h.makeMockPlayer(GameType.SURVIVAL),"audit",0,id),"journaled transfer");
        var saved=ledger.save(new CompoundTag(),level.registryAccess());
        var restored=new CompanionLedger(saved.copy());
        restored.journal.attach(level);
        restored.journal.login(p);
        h.assertTrue(!restored.safety.blocked(id) && restored.journal.evidence(id).contains("item"),"clean receipt rejected");
        saved.getCompound("receipts").remove(id);
        var torn=new CompanionLedger(saved);
        torn.journal.attach(level);
        h.assertTrue(torn.safety.blocked(id) && !torn.registry.matches(item),"journal ahead of world ignored");
        Patterns.data(p).getCompound("custodyReceipts").remove(id);
        restored.journal.login(p);
        h.assertTrue(restored.safety.blocked(id),"player rollback ignored");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void legacyReturnToActualHolder(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var q=h.makeMockPlayer(GameType.SURVIVAL);
        var item=toy();
        Companions.sewn(p,item);
        var level=h.getLevel();
        var ledger=CompanionLedger.get(level);
        var drop=new ItemEntity(level,0,0,0,item);
        h.assertTrue(ledger.desk.deposit(drop,p.getUUID()),"deposit");
        var saved=ledger.save(new CompoundTag(),level.registryAccess());
        saved.remove("identities");
        var row=saved.getCompound("desk").getCompound(ServiceDesk.key(item));
        row.putString("owner",q.getStringUUID());
        String ticket=row.getString("ticket");
        var legacy=new CompanionLedger(saved);
        legacy.returns.index(level.registryAccess());
        var migrated=legacy.desk.snapshot(p).getFirst();
        h.assertTrue(legacy.desk.snapshot(q).isEmpty() && !ticket.equals(migrated.getString("ticket"))
                && !legacy.desk.handle(q,ticket,"claim"),"legacy thrower retained old ticket");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void unownedTemporaryCustody(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var item=toy();
        // A dev.30 numbered doll without an enrolled owner still has temporary custody.
        Companions.ensureSerial(p,item);
        var level=h.getLevel();
        item.getItem().inventoryTick(item,level,p,0,false);
        var drop=new ItemEntity(level,0,level.getMinBuildHeight()-40,0,item);
        drop.tick();
        CompanionLedger.get(level).deliver(p);
        h.assertTrue(drop.isRemoved() && Companions.id(item).equals(Companions.id(p.getMainHandItem()))
                && Companions.holder(p.getMainHandItem())==null && Companions.snapshot(p).isEmpty(),
                "temporary protection enrolled or lost the item");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void menuCursorIsNotOfflineInventory(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var item=toy();
        Companions.sewn(p,item);
        var presence=CompanionLedger.get(h.getLevel()).presence;
        p.containerMenu.setCarried(item);
        presence.remember(p);
        h.assertTrue(!presence.offline(ServiceDesk.key(item)),"closing cursor permanently reserved");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        p.getInventory().setItem(0,item);
        presence.remember(p);
        h.assertTrue(presence.offline(ServiceDesk.key(item)),"real offline item missing");
        presence.clear(p);
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=150)
    public static void deathModRestoredOriginal(GameTestHelper h) {
        var p=h.makeMockServerPlayerInLevel();
        var item=toy();
        Companions.sewn(p,item);
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(1,1,1)).getCenter();
        p.setPos(pos);
        var ledger=CompanionLedger.get(level);
        var drop=new ItemEntity(level,pos.x,pos.y,pos.z,item.copy());
        h.assertTrue(ledger.recover(drop,p.getUUID(),"death"),"death queue rejected");
        ledger.deliver(p);
        h.assertTrue(p.getMainHandItem().isEmpty(),"delivery raced respawn mod");
        p.setItemInHand(InteractionHand.OFF_HAND,item);
        h.runAfterDelay(65,()->{
            try {
                ledger.deliver(p);
                var id=ServiceDesk.key(item);
                h.assertTrue(ledger.safety.reason(id).equals("death_custody") && p.getMainHandItem().isEmpty(),
                        "death copy delivered over restored original");
                h.assertTrue(CustodyRepair.reconcile(p,Companions.id(item)) && !ledger.reserved(id)
                        && ItemStack.matches(item,p.getOffhandItem()),"identical death copy could not be reconciled");
            } finally { level.removePlayerImmediately(p,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void acknowledgeOnlyDetachedParcel(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var level=h.getLevel();
        var ledger=CompanionLedger.get(level);
        var item=toy();
        Companions.sewn(player,item);
        var serial=Companions.id(item);
        var id=serial.toString();
        h.assertTrue(ledger.desk.deposit(new ItemEntity(level,0,0,0,item.copy()),player.getUUID()),"deposit failed");
        ledger.safety.hold(id,"journal_mismatch");
        player.getInventory().setItem(4,item);
        h.assertTrue(!CustodyRepair.reconcile(player,serial),"duplicate parcel reactivated");
        player.getInventory().removeItemNoUpdate(4);
        h.assertTrue(CustodyRepair.reconcile(player,serial) && ledger.desk.occupied(id)
                && !ledger.safety.blocked(id),"verified parcel still blocked");
        h.succeed();
    }
}
