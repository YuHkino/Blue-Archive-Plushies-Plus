package dev.bapp;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class RecoveryTests {
    private static void loss(GameTestHelper h,net.minecraft.world.entity.player.Player owner,ItemStack original) {
        Companions.sewn(owner,original);
        var pos=h.absolutePos(new BlockPos(1,1,1)).getCenter();
        var drop=new ItemEntity(h.getLevel(),pos.x,pos.y,pos.z,original.copy());
        drop.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(drop,h.getLevel()));
        h.assertTrue(!ServiceDesk.of(owner).snapshot(owner).getFirst().contains("ticket"),"unverified claim exposed");
    }

    @GameTest(template="empty")
    public static void restoredParcelSurvivesStaleDrops(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var original=new ItemStack(Bapp.PLUSHIES.get("hina").get());
        loss(h,p,original);
        var ledger=CompanionLedger.get(h.getLevel());
        var desk=ledger.desk;
        var serial=Companions.id(original);
        h.assertTrue(desk.restore(p,serial.toString()),"failed to restore");
        String ticket=desk.snapshot(p).getFirst().getString("ticket");
        var stale=new ItemEntity(h.getLevel(),0,0,0,original.copy());
        ServiceDesk.joined(new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(stale,h.getLevel()));
        desk.acquired(original);
        h.assertTrue(!ledger.recover(stale,p.getUUID(),"void") && !desk.deposit(stale,p.getUUID()),"stale enqueued");
        stale.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(stale,h.getLevel()));
        h.assertTrue(desk.handle(p,ticket,"claim") && Companions.generation(p.getMainHandItem())==1,"parcel lost");
        Companions.event(p,original,"hug");
        h.assertTrue(!Companions.snapshot(p).getFirst().contains("hug"),"stale events earned bond");
        h.assertTrue(Companions.retire(p,serial),"retirement failed");
        var retired=original.copy();
        Companions.setGeneration(retired,1);
        var last=new ItemEntity(h.getLevel(),0,0,0,retired);
        last.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(last,h.getLevel()));
        h.assertTrue(desk.snapshot(p).isEmpty(),"retired loss ticket reappeared");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void lossChecksPhysicalStorage(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var original=new ItemStack(Bapp.PLUSHIES.get("hina").get());
        loss(h,p,original);
        var ledger=CompanionLedger.get(h.getLevel());
        var desk=ledger.desk;
        var id=Companions.id(original).toString();
        var pos=h.absolutePos(new BlockPos(1,1,1));
        var box=new ItemStack(Blocks.SHULKER_BOX);
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(original)));
        h.getLevel().setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
        var barrel=(Container)h.getLevel().getBlockEntity(pos);
        barrel.setItem(0,box);
        h.assertTrue(!desk.restore(p,id),"nested container ignored");
        barrel.removeItemNoUpdate(0);
        p.getEnderChestInventory().setItem(1,original);
        h.assertTrue(!desk.restore(p,id),"ender chest ignored");
        ledger.presence.remember(p);
        p.getEnderChestInventory().removeItemNoUpdate(1);
        var saved=ledger.save(new CompoundTag(),p.registryAccess());
        h.assertTrue(new CompanionLedger(saved).presence.offline(id) && !desk.restore(p,id),"offline witness ignored");
        ledger.presence.clear(p);
        p.containerMenu.setCarried(original);
        h.assertTrue(!desk.restore(p,id) && ledger.generation(id)==0,"cursor ignored or generation advanced");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(desk.restore(p,id) && ledger.generation(id)==1,"ticket not reusable");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void detachedReturnsAreExclusive(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var q=h.makeMockPlayer(GameType.SURVIVAL);
        var original=new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p,original);
        var level=h.getLevel();
        var ledger=CompanionLedger.get(level);
        var first=new ItemEntity(level,0,0,0,original.copy());
        first.setThrower(q);
        var second=new ItemEntity(level,0,0,0,original.copy());
        h.assertTrue(ServiceDesk.owner(first).equals(p.getUUID()) && !ledger.recover(first,q.getUUID(),"void"),
                "thrower replaced holder");
        h.assertTrue(ledger.recover(first,p.getUUID(),"void") && !ledger.recover(second,p.getUUID(),"void")
                && !ledger.desk.deposit(second,p.getUUID()) && !Companions.retire(p,Companions.id(original)),
                "double booking or destructive escrow");
        var snapshot=ledger.save(new CompoundTag(),level.registryAccess());
        snapshot.getCompound("generations").putLong(Companions.id(original).toString(),1);
        new CompanionLedger(snapshot).deliver(p);
        h.assertTrue(p.getMainHandItem().isEmpty(),"stale pending delivered");
        ledger.deliver(p);
        ledger.deliver(p);
        h.assertTrue(ItemStack.matches(original,p.getMainHandItem()) && p.getInventory().getItem(1).isEmpty(),
                "return was not single-use");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void searchDoesNotOpenLoot(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
        var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)level.getBlockEntity(pos);
        var cart=new net.minecraft.world.entity.vehicle.MinecartChest(level,pos.getX(),pos.getY(),pos.getZ());
        var loot=net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON;
        barrel.setLootTable(loot);
        cart.setLootTable(loot);
        var search=new CompanionSearch(level,UUID.randomUUID());
        search.find((Container)cart);
        search.find((Container)barrel);
        h.assertTrue(barrel.getLootTable()==loot && cart.getLootTable()==loot,"search unpacked loot");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void placementBlocksRecovery(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var q=h.makeMockPlayer(GameType.SURVIVAL);
        var item=Bapp.PLUSHIES.get("hina").get();
        var original=new ItemStack(item);
        loss(h,p,original);
        var level=h.getLevel();
        var ledger=CompanionLedger.get(level);
        var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,item.getBlock().defaultBlockState());
        ((PlushEntity)level.getBlockEntity(pos)).store(original);
        h.assertTrue(!ledger.desk.restore(p,Companions.id(original).toString()) && !Companions.adopt(q,original.copy())
                && ledger.generation(Companions.id(original).toString())==0,"placed original superseded");
        level.removeBlock(pos,false);
        h.assertTrue(ledger.desk.restore(p,Companions.id(original).toString()),"removed anchor stuck");
        h.succeed();
    }
}
