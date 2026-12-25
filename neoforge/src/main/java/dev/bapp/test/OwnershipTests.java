package dev.bapp;

import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class OwnershipTests {
    private static ItemStack toy() { return new ItemStack(Bapp.PLUSHIES.get("hina").get()); }

    @GameTest(template="empty")
    public static void giftRevokesAuthority(GameTestHelper h) {
        var level=h.getLevel();
        var a=h.makeMockServerPlayerInLevel();
        var b=h.makeMockPlayer(GameType.SURVIVAL);
        try {
            var stack=toy();
            Companions.sewn(a,stack);
            var serial=Companions.id(stack);
            var session=new CompanionLocate.Session(serial,level);
            long now=level.getGameTime();
            var desk=ServiceDesk.of(a);
            a.setItemInHand(InteractionHand.OFF_HAND,stack);
            a.getInventory().setItem(4,new ItemStack(Bapp.GIFT.get()));
            h.assertTrue(!Companions.adopt(b,stack.copy()),"copied offhand displaced a live original");
            h.assertTrue(CompanionRegistry.canRetire(a,serial) && session.valid(a,now),"owner rejected");
            h.assertTrue(desk.send(a,b,"hello",0,serial.toString()),"gift rejected");
            h.assertTrue(!Companions.retire(a,serial) && session.refresh(a,now).state().equals("desk")
                    && !Companions.adopt(b,stack.copy()),"escrow bypass");
            h.assertTrue(desk.handle(b,desk.snapshot(b).getFirst().getString("ticket"),"claim"),"claim failed");
            h.assertTrue(!session.valid(a,now) && session.refresh(a,now).state().equals("clear")
                    && !Companions.retire(a,serial) && !Companions.snapshot(a).getFirst().getBoolean("managed"),
                    "history retained active permissions");
            h.assertTrue(Companions.erasePersonal(a,serial) && CompanionRegistry.canRetire(b,serial)
                    && Companions.registered(b,serial),"personal erase affected new owner");
            var saved=CompanionLedger.get(level).save(new CompoundTag(),level.registryAccess());
            var copy=new CompanionLedger(saved);
            h.assertTrue(copy.registry.owns(b,serial.toString()) && !copy.registry.owns(a,serial.toString()),"lost ownership");
            saved.remove("identities");
            var migrated=new CompanionLedger(saved);
            h.assertTrue(!migrated.registry.owns(b,serial.toString()),"history used as proof");
            migrated.registry.observe(b.getMainHandItem());
            h.assertTrue(migrated.registry.owns(b,serial.toString()),"legacy physical item not recognized");
        } finally { level.removePlayerImmediately(a,Entity.RemovalReason.DISCARDED); }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void copiesAndMovement(GameTestHelper h) {
        var a=h.makeMockPlayer(GameType.CREATIVE);
        var b=h.makeMockPlayer(GameType.CREATIVE);
        var stack=toy();
        Companions.ensureSerial(a,stack);
        var serial=Companions.id(stack);
        var index=CompanionLedger.get(h.getLevel()).copies;
        a.getInventory().setItem(0,stack);
        var seen=index.begin(a);
        index.inspect(a,stack,seen);
        var copy=stack.copy();
        index.inspect(a,copy,seen);
        var safety=CompanionLedger.get(h.getLevel()).safety;
        h.assertTrue(serial.equals(Companions.id(copy)) && safety.blocked(serial.toString())
                && !Companions.adopt(a,stack),"unowned duplicate was legitimized");
        safety.release(serial.toString());
        var moved=a.getInventory().removeItemNoUpdate(0);
        b.getInventory().setItem(0,moved);
        index.inspect(b,moved,index.begin(b));
        h.assertTrue(serial.equals(Companions.id(moved)),"moving changed serial");
        Companions.adopt(b,moved);
        var foreign=moved.copy();
        a.getInventory().setItem(0,foreign);
        index.inspect(a,foreign,index.begin(a));
        h.assertTrue(serial.equals(Companions.id(foreign)) && safety.blocked(serial.toString())
                && !ServiceDesk.permitted(b,moved)
                && serial.equals(Companions.id(moved)) && Companions.snapshot(a).isEmpty(),"duplicate took ownership");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void pickupUsesLiveStack(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var stack=toy();
        Companions.adopt(player,stack);
        var id=Companions.id(stack);
        player.getInventory().setItem(0,stack);
        Companions.erasePersonal(player,id);
        var drop=new ItemEntity(h.getLevel(),0,0,0,player.getInventory().removeItemNoUpdate(0));
        drop.playerTouch(player);
        var actual=player.getMainHandItem();
        h.assertTrue(id.equals(Companions.id(actual)) && !Companions.dormant(player,actual)
                && Companions.registered(player,id),"pickup updated only a defensive copy");
        Companions.erasePersonal(player,id);
        Companions.event(player,actual,"music");
        h.assertTrue(!Companions.registered(player,id),"passive music re-enrolled item");
        actual.getItem().releaseUsing(actual,h.getLevel(),player,0);
        h.assertTrue(Companions.registered(player,id),"active hug did not wake profile");
        Companions.erasePersonal(player,id);
        h.assertTrue(Companions.adopt(player,actual),"manual re-enrollment rejected");
        h.succeed();
    }
}
