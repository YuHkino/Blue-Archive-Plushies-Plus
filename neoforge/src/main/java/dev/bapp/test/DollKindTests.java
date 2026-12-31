package dev.bapp;

import java.util.*;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class DollKindTests {
    private static ItemStack standard(int count) {
        return new ItemStack(Bapp.PLUSHIES.get("hina").get(), count);
    }

    @GameTest(template = "empty")
    public static void batchCost(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        p.setPos(pos.getCenter());
        h.getLevel().setBlockAndUpdate(pos, Bapp.STATION.get().defaultBlockState());
        Patterns.learn(p, "hina");
        var inv = p.getInventory();
        var menu = new SewingMenu(1, inv, ContainerLevelAccess.create(h.getLevel(), pos));
        int i = menu.designs.indexOf("hina");
        inv.setItem(1, new ItemStack(Items.WHITE_WOOL, 32));
        inv.setItem(2, new ItemStack(Items.STRING, 63));
        int action = SewingMenu.production(i, 16, false);
        h.assertTrue(
                !menu.clickMenuButton(p, action)
                        && inv.getItem(1).getCount() == 32
                        && !menu.clickMenuButton(p, action + 1000),
                "partial payment or oversized batch");
        inv.getItem(2).grow(1);
        h.assertTrue(
                menu.clickMenuButton(p, action)
                        && inv.isEmpty()
                        && menu.doll().getCount() == 16
                        && DollKind.standard(menu.doll())
                        && menu.doll().getMaxStackSize() == 16
                        && Companions.snapshot(p).isEmpty()
                        && Patterns.collected(p, "hina"),
                "bad batch");
        h.assertTrue(
                !menu.clickMenuButton(p, SewingMenu.CHARGE)
                        && !menu.quickMoveStack(p, 0).isEmpty()
                        && menu.doll().isEmpty(),
                "batch output stuck");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void splitOne(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var inv = p.getInventory();
        var stack = standard(16);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var token = Registration.preview(p);
        for (int i = 0; i < 36; i++) {
            inv.setItem(i, new ItemStack(Items.STONE));
        }
        h.assertTrue(
                !Registration.confirm(p, token) && stack.getCount() == 16, "full bag ate a doll");
        inv.removeItemNoUpdate(0);
        token = Registration.preview(p);
        stack.shrink(1);
        h.assertTrue(!Registration.confirm(p, token), "accepted changed source");
        stack.grow(1);
        token = Registration.preview(p);
        h.assertTrue(
                Registration.confirm(p, token) && !Registration.confirm(p, token),
                "adoption replay");
        var partner = inv.getItem(0);
        h.assertTrue(
                stack.getCount() == 15
                        && DollKind.standard(stack)
                        && Companions.id(stack) == null
                        && partner.getCount() == 1
                        && partner.getMaxStackSize() == 1
                        && Companions.registered(p, Companions.id(partner))
                        && !CompanionLedger.get(h.getLevel())
                                .view(ServiceDesk.key(partner))
                                .contains("maker"),
                "split identity");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void consecutiveAdoptions(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.OFF_HAND, standard(2));
        var home = TabletItem.Progress.home(p);
        var first = home.offhand();
        h.assertTrue(
                Registration.preview(p).equals(first) && Registration.confirm(p, first),
                "first adoption");
        var filter =
                new Companions.Query(
                        "no_such_role", Set.of(), Companions.Order.RECENT, false, false);
        var view = TabletItem.Progress.partners(p, 0, filter, 1).mergePage(home);
        h.assertTrue(
                view.cursor().partners() == 0
                        && view.cursor().homeTotal() == 1
                        && view.collected().size() == 1
                        && !view.cursor().featured().isEmpty(),
                "filtered summary");
        var second = view.offhand();
        h.assertTrue(
                !second.equals(first)
                        && !Registration.confirm(p, first)
                        && Registration.confirm(p, second)
                        && !Registration.confirm(p, second),
                "replay consumed current offer");
        var updated =
                TabletItem.Progress.partners(p, 0, Companions.Query.DEFAULT, 2).mergePage(view);
        h.assertTrue(
                updated.cursor().homeTotal() == 2
                        && updated.offhand().equals(ServiceDesk.key(p.getOffhandItem())),
                "offhand or summary out of date");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void plainScale(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(h.getLevel());
        int before = ledger.registry.size();
        long start = System.nanoTime();
        for (int i = 0; i < 10000; i++) {
            var stack = standard(1 + i % 16);
            stack.getItem().inventoryTick(stack, h.getLevel(), p, 0, false);
            h.assertTrue(Companions.id(stack) == null, "auto numbered");
        }
        com.mojang.logging.LogUtils.getLogger()
                .info("BAPP plainScale 10000 stacks {} ms", (System.nanoTime() - start) / 1000000);
        var single = standard(1);
        var fuel = new ItemStack(Items.TOTEM_OF_UNDYING);
        var drop = new ItemEntity(h.getLevel(), 0, 0, 0, single);
        drop.setThrower(p);
        ServiceDesk.expire(new ItemExpireEvent(drop));
        h.assertTrue(
                before == ledger.registry.size()
                        && Companions.snapshot(p).isEmpty()
                        && !ledger.recover(drop, p.getUUID(), "void")
                        && !drop.isRemoved()
                        && !Rescue.charge(p, single, fuel)
                        && fuel.getCount() == 1,
                "standard acquired companion privileges");
        h.succeed();
    }
}
