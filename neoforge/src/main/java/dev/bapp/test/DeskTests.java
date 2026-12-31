package dev.bapp.test;

import dev.bapp.*;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class DeskTests {
    private static ItemStack prepare(Player p) {
        var s = new ItemStack(Bapp.PLUSHIES.get("koyuki-ice").get());
        p.setItemInHand(InteractionHand.OFF_HAND, s);
        p.getInventory().setItem(7, new ItemStack(Bapp.GIFT.get(), 2));
        Companions.adopt(p, s);
        Rescue.charge(p, s, new ItemStack(Items.TOTEM_OF_UNDYING));
        Companions.event(p, s, "hug");
        return s;
    }

    private static String serial(ItemStack stack) {
        return Companions.id(stack).toString();
    }

    @GameTest(template = "empty")
    public static void gifts(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var c = h.makeMockPlayer(GameType.SURVIVAL);
        var desk = ServiceDesk.of(a);
        var s = prepare(a);
        var id = serial(s);
        h.assertTrue(
                !desk.send(a, a, "self", 0, id)
                        && !desk.send(a, b, "x".repeat(81), 0, id)
                        && !desk.send(a, b, "hello", 5, id)
                        && !desk.send(a, b, "hello", 1, "wrong"),
                "invalid gift");
        h.assertTrue(
                desk.send(a, b, "先生，お元気で！", 2, id)
                        && a.getOffhandItem().isEmpty()
                        && a.getInventory().getItem(7).getCount() == 1,
                "escrow");
        String ticket = desk.snapshot(b).getFirst().getString("ticket");
        var sent = new Companions.Query("", Set.of(), Companions.Order.RECENT, false, true);
        h.assertTrue(Companions.query(a, 0, sent).total() == 0, "pending gift counted");
        h.assertTrue(
                !desk.handle(c, ticket, "claim") && desk.snapshot(c).isEmpty(), "other player");
        var progress = TabletItem.Progress.snapshot(b, TabletItem.Progress.Reply.FAILED);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            TabletItem.Progress.CODEC.encode(buf, progress);
            h.assertTrue(
                    progress.equals(TabletItem.Progress.CODEC.decode(buf))
                            && !progress.desk().getFirst().contains("parcel"),
                    "desk codec");
        } finally {
            buf.release();
        }
        var saved =
                CompanionLedger.get(h.getLevel())
                        .save(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(
                new CompanionLedger(saved).desk.snapshot(b).equals(desk.snapshot(b)),
                "mail lost on restart");
        h.assertTrue(
                desk.handle(b, ticket, "claim")
                        && !desk.handle(a, ticket, "claim")
                        && !desk.handle(b, ticket, "claim"),
                "claim twice");
        var received = b.getMainHandItem();
        h.assertTrue(
                Companions.query(a, 0, sent).total() == 1
                        && Companions.query(b, 0, sent).total() == 0
                        && Companions.query(c, 0, sent).total() == 0,
                "outgoing gift privacy");
        var record = Companions.snapshot(b).getFirst();
        h.assertTrue(
                Rescue.charged(received)
                        && serial(received).equals(id)
                        && record.getCompound("memories").contains("gift")
                        && !record.contains("hug")
                        && record.getCompound("total").getInt("giftCount") == 1,
                "lost data");
        var drop = new ItemEntity(h.getLevel(), 0, 0, 0, b.getInventory().removeItemNoUpdate(0));
        drop.tick();
        h.assertTrue(
                desk.snapshot(a).isEmpty() && desk.snapshot(b).getFirst().contains("pos"),
                "previous owner sees location");
        Companions.adopt(a, received);
        var old = Companions.snapshot(a).getFirst();
        h.assertTrue(
                old.getLong("hug") == 1 && old.getCompound("memories").contains("reunion"),
                "returning companion");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mailReturns(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var desk = ServiceDesk.of(a);
        var id = serial(prepare(a));
        h.assertTrue(desk.send(a, b, "gift", 1, id), "send");
        var ticket = desk.snapshot(a).getFirst().getString("ticket");
        h.assertTrue(
                desk.handle(b, ticket, "decline")
                        && !desk.handle(b, ticket, "claim")
                        && desk.snapshot(b).isEmpty(),
                "decline");
        h.assertTrue(
                desk.handle(a, desk.snapshot(a).getFirst().getString("ticket"), "claim"),
                "take back");
        a.setItemInHand(InteractionHand.OFF_HAND, a.getInventory().removeItemNoUpdate(0));
        h.assertTrue(desk.send(a, b, "again", 0, id), "resend");
        ticket = desk.snapshot(a).getFirst().getString("ticket");
        h.assertTrue(
                desk.handle(a, ticket, "claim")
                        && desk.snapshot(b).isEmpty()
                        && id.equals(serial(a.getMainHandItem())),
                "withdraw");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void hopperTransfer(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var desk = ServiceDesk.of(p);
        var stack = prepare(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var level = h.getLevel();
        var pos = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        level.setBlockAndUpdate(
                pos, net.minecraft.world.level.block.Blocks.HOPPER.defaultBlockState());
        var hopper =
                (net.minecraft.world.level.block.entity.HopperBlockEntity)
                        level.getBlockEntity(pos);
        var drop =
                new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, stack);
        drop.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        drop.setNoGravity(true);
        level.addFreshEntity(drop);
        drop.tick();
        h.assertTrue(!desk.snapshot(p).isEmpty(), "drop not tracked");
        h.assertTrue(
                net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(hopper, drop)
                        && ItemStack.matches(stack, hopper.getItem(0)),
                "hopper transfer failed");
        h.assertTrue(desk.snapshot(p).isEmpty(), "hopper item recoverable");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void uncertainRemoval(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var desk = ServiceDesk.of(p);
        var s = prepare(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var center = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1)).getCenter();
        var drop = new ItemEntity(level, center.x, center.y, center.z, s);
        drop.tick();
        var event = new ItemExpireEvent(drop);
        event.addExtraLife(600);
        ServiceDesk.expire(event);
        h.assertTrue(!drop.isRemoved(), "ignored extension");
        drop.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(drop, level));
        var record = desk.snapshot(p).getFirst();
        h.assertTrue(
                "unknown".equals(record.getString("state"))
                        && !record.contains("ticket")
                        && !record.contains("parcel"),
                "recovery candidate");
        var evidence =
                CompanionLedger.get(level)
                        .save(new CompoundTag(), level.registryAccess())
                        .getCompound("desk")
                        .getCompound(serial(s));
        h.assertTrue(
                !evidence.isEmpty()
                        && !evidence.contains("ticket")
                        && !evidence.contains("backup")
                        && !evidence.contains("parcel"),
                "unverified loss stored a claim");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void inboxRecovery(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var desk = ServiceDesk.of(p);
        var original = prepare(p).copy();
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var center = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1)).getCenter();
        var drop = new ItemEntity(level, center.x, center.y, center.z, original.copy());
        drop.setNoGravity(true);
        level.addFreshEntity(drop);
        for (int i = 0; i < 21; i++) drop.tick();
        drop.setItem(ItemStack.EMPTY);
        drop.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(drop, level));
        var row = desk.snapshot(p).getFirst();
        h.assertTrue(
                "unknown".equals(row.getString("state")) && !row.contains("ticket"),
                "unobserved loss recorded");
        h.assertTrue(
                !desk.handle(p, UUID.randomUUID().toString(), "claim"), "unconfirmed recovery");
        h.assertTrue(RecoveryTests.deposit(p, original.copy(), center), "physical deposit");
        String ticket = desk.snapshot(p).getFirst().getString("ticket");
        h.assertTrue(
                desk.handle(p, ticket, "claim") && !desk.handle(p, ticket, "claim"),
                "reviewed inbox claim once");
        var claimed = p.getMainHandItem();
        h.assertTrue(ItemStack.matches(claimed, original), "physical parcel changed");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void inboxRecoveryFullInventory(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var desk = ServiceDesk.of(p);
        var original = prepare(p).copy();
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var center = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1)).getCenter();
        var drop = new ItemEntity(level, center.x, center.y, center.z, original.copy());
        h.assertTrue(RecoveryTests.deposit(p, drop.getItem(), center), "deposit");
        String ticket = desk.snapshot(p).getFirst().getString("ticket");
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            p.getInventory().setItem(i, new ItemStack(Items.STONE));
        h.assertTrue(
                !desk.handle(p, ticket, "claim")
                        && "safe".equals(desk.snapshot(p).getFirst().getString("state")),
                "full inventory lost recovery parcel");
        p.getInventory().setItem(8, ItemStack.EMPTY);
        h.assertTrue(
                desk.handle(p, ticket, "claim")
                        && serial(original).equals(serial(p.getInventory().getItem(8))),
                "recovery claim after making room");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void restoredOriginal(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var desk = ServiceDesk.of(p);
        var s = prepare(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var center = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1)).getCenter();
        h.assertTrue(RecoveryTests.deposit(p, s.copy(), center), "deposit");
        var ticket = desk.snapshot(p).getFirst().getString("ticket");
        p.getInventory().setItem(6, s);
        h.assertTrue(
                !desk.handle(p, ticket, "claim")
                        && !p.getInventory().getItem(6).isEmpty()
                        && p.getMainHandItem().isEmpty(),
                "existing copy must prevent duplicate delivery");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void serverPolicy(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var s = prepare(p);
        var level = h.getLevel();
        var desk = ServiceDesk.of(p);
        var bind = CompanionEvents.BIND;
        var auto = CompanionEvents.AUTO;
        boolean prev = bind.get(), old = auto.get();
        try {
            bind.set(true);
            auto.set(true);
            var drop = new ItemEntity(level, 0, 0, 0, s.copy());
            var e =
                    new net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre(
                            q, drop);
            ServiceDesk.pickup(e);
            h.assertTrue(
                    e.canPickup() == net.neoforged.neoforge.common.util.TriState.FALSE,
                    "unbound pickup");
            Companions.acquire(q, s);
            h.assertTrue(Companions.snapshot(q).isEmpty(), "stolen ownership");
            h.assertTrue(desk.send(p, q, "official", 0, serial(s)), "transfer");
            h.assertTrue(
                    desk.handle(q, desk.snapshot(q).getFirst().getString("ticket"), "claim"),
                    "accept bound");
            var accepted = q.getInventory().removeItemNoUpdate(0);
            h.assertTrue(
                    serial(accepted).equals(serial(s)) && Companions.snapshot(q).size() == 1,
                    "bound transfer");
            var next = new ItemEntity(level, 0, 0, 0, accepted);
            next.lifespan = 1;
            next.tick();
            CompanionLedger.get(level).deliver(q);
            h.assertTrue(
                    next.isRemoved()
                            && ItemStack.matches(accepted, q.getMainHandItem())
                            && desk.snapshot(q).isEmpty(),
                    "auto-return setting");
        } finally {
            bind.set(prev);
            auto.set(old);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void giftRecipe(GameTestHelper h) {
        var level = h.getLevel();
        var grid =
                net.minecraft.world.item.crafting.CraftingInput.of(
                        3,
                        1,
                        List.of(
                                new ItemStack(Items.PAPER),
                                new ItemStack(Items.STRING),
                                new ItemStack(Items.PAPER)));
        var recipe =
                level.getRecipeManager()
                        .getRecipeFor(
                                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level)
                        .orElseThrow();
        h.assertTrue(
                recipe.value().assemble(grid, level.registryAccess()).is(Bapp.GIFT.get()),
                "gift recipe");
        h.succeed();
    }
}
