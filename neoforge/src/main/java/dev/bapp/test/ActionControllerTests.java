package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class ActionControllerTests {
    private static ItemStack doll(String id) {
        return new ItemStack(Bapp.PLUSHIES.get(id).get());
    }

    private static PlushEntity placed(
            GameTestHelper h, String id, net.minecraft.world.entity.player.Player p) {
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var item = Bapp.PLUSHIES.get(id).get();
        var stack = doll(id);
        Companions.adopt(p, stack);
        h.getLevel().setBlockAndUpdate(pos, item.getBlock().defaultBlockState());
        item.getBlock()
                .setPlacedBy(h.getLevel(), pos, item.getBlock().defaultBlockState(), p, stack);
        p.setPos(pos.getCenter().add(0, 0, 1));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        return (PlushEntity) h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "empty")
    public static void actionCatalogue(GameTestHelper h) {
        var catalogue = Motions.catalogue();
        h.assertTrue(
                catalogue.entries().size() == 2 && catalogue.capacity() == 8, "reviewed exports");
        for (String target : Bapp.PLUSHIES.keySet()) {
            var wheel = catalogue.wheel().layout(target, catalogue.capacity());
            h.assertTrue(
                    wheel.ring().size() == (Set.of("haruka", "rio").contains(target) ? 2 : 1),
                    "role scope " + target);
        }
        for (var entry : catalogue.entries().values()) {
            var action = entry.action();
            h.assertTrue(
                    action.oneShot() && action.clip().hasParts() && action.clip().seconds() > 10,
                    "source motion");
            h.assertTrue(entry.models().keySet().equals(action.targets()), "part binding");
            h.assertTrue(
                    action.time(Dance.IDLE, 100, 100, 0).isPresent()
                            && action.time(Dance.IDLE, 100, 400, 0).isEmpty(),
                    "without music");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void actionOffhand(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        h.assertTrue(!ActionController.choose(p, null, "default"), "no target");
        var s = doll("haruka");
        p.setItemInHand(InteractionHand.OFF_HAND, s);
        h.assertTrue(
                !ActionController.choose(p, null, "sakurono_rio")
                        && !ActionController.choose(p, null, "unknown"),
                "invalid action");
        h.assertTrue(
                ActionController.choose(p, null, "sakurono_haruka")
                        && Motions.selected(s).equals("sakurono_haruka"),
                "save choice");
        h.assertTrue(
                s.getCount() == 1 && Motions.selected(s.copy()).equals("sakurono_haruka"),
                "keep stack");
        s.setCount(2);
        h.assertTrue(!ActionController.choose(p, null, "default"), "stacked target");
        s.setCount(1);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(!ActionController.choose(p, null, "default"), "controller required");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        h.assertTrue(
                ActionController.choose(p, null, "default") && Motions.selected(s).isEmpty(),
                "default clears only selection");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void actionPersistence(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var entity = placed(h, "haruka", p);
        h.assertTrue(ActionController.choose(p, entity, "sakurono_haruka"), "placed play");
        long start = h.getLevel().getGameTime();
        h.assertTrue(
                entity.actionStart() == start && entity.clock().beat() == 0,
                "authoritative no-music start");
        var registry = h.getLevel().registryAccess();
        var saved = entity.saveWithFullMetadata(registry);
        h.assertTrue(
                !saved.contains("actionStart") && !saved.contains("action"),
                "transient clock saved");
        var copy = new PlushEntity(entity.getBlockPos(), entity.getBlockState());
        copy.loadWithComponents(entity.getUpdateTag(registry), registry);
        h.assertTrue(
                copy.action().equals(entity.action()) && copy.actionStart() == start,
                "public clock sync");
        h.assertTrue(!entity.getUpdateTag(registry).contains("plush"), "private stack leaked");
        entity.loadWithComponents(saved, registry);
        h.assertTrue(
                entity.action().equals("sakurono_haruka") && entity.actionStart() == Long.MIN_VALUE,
                "load restarted once");
        var stack = ItemStack.parseOptional(registry, saved.getCompound("plush"));
        h.assertTrue(Motions.selected(stack).equals("sakurono_haruka"), "pickup data");
        h.assertTrue(ActionController.choose(p, entity, "sakurono_haruka"), "replay before pin");
        var playing = entity.getUpdateTag(registry);
        playing.putLong("start", start - 12);
        playing.putInt("beat", 10);
        playing.putLong("stop", -1);
        entity.loadWithComponents(playing, registry);
        float expected =
                entity.yaw(
                        (float)
                                Motions.catalogue()
                                        .wheel()
                                        .resolve("haruka", entity.action())
                                        .clip()
                                        .root()
                                        .sample(0)
                                        .rotation()
                                        .y());
        var hit =
                new BlockHitResult(
                        entity.getBlockPos().getCenter(),
                        Direction.UP,
                        entity.getBlockPos(),
                        false);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.PIN.get()));
        p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(entity.pinned(), "pin");
        h.assertTrue(
                Math.abs(net.minecraft.util.Mth.wrapDegrees(entity.yaw(0) - expected)) < .01
                        && entity.actionStart() == Long.MIN_VALUE,
                "pin captured background music instead of active action");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        h.assertTrue(
                ActionController.choose(p, entity, "sakurono_haruka")
                        && entity.pinned()
                        && entity.actionStart() == Long.MIN_VALUE,
                "action overrode pin");
        h.assertTrue(!ActionController.choose(p, entity, "sakurono_rio"), "cross role");
        p.setPos(entity.getBlockPos().getCenter().add(100, 0, 0));
        h.assertTrue(!ActionController.choose(p, entity, "default"), "range");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void actionPermissions(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var entity = placed(h, "rio", p);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        q.setPos(p.position());
        q.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        boolean old = CompanionEvents.BIND.get();
        try {
            CompanionEvents.BIND.set(true);
            h.assertTrue(!ActionController.choose(q, entity, "sakurono_rio"), "bound ownership");
            h.assertTrue(ActionController.choose(p, entity, "sakurono_rio"), "owner rejected");
            CompanionEvents.BIND.set(false);
            h.assertTrue(ActionController.choose(q, entity, "default"), "unbound sharing");
        } finally {
            CompanionEvents.BIND.set(old);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void actionCodecs(GameTestHelper h) {
        var registry = h.getLevel().registryAccess();
        var b =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), registry);
        try {
            var packet = new ActionWheel(UUID.randomUUID(), "rio", "sakurono_rio", true);
            ActionWheel.CODEC.encode(b, packet);
            h.assertTrue(ActionWheel.CODEC.decode(b).equals(packet), "open codec");
            b.clear();
            var choice = new ActionWheel.Choice(packet.token(), "default");
            ActionWheel.Choice.CODEC.encode(b, choice);
            h.assertTrue(ActionWheel.Choice.CODEC.decode(b).equals(choice), "choice codec");
        } finally {
            b.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void actionStaleOffers(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        try {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
            var original = doll("rio");
            p.setItemInHand(InteractionHand.OFF_HAND, original);
            var offer = ActionWheel.offer(p, null);
            p.setItemInHand(InteractionHand.OFF_HAND, original.copy());
            h.assertTrue(
                    !ActionWheel.choose(p, offer.token(), "sakurono_rio"), "offhand replacement");
            offer = ActionWheel.offer(p, null);
            h.assertTrue(
                    ActionWheel.choose(p, offer.token(), "sakurono_rio")
                            && !ActionWheel.choose(p, offer.token(), "default"),
                    "replayed offer");
            offer = ActionWheel.offer(p, null);
            h.assertTrue(!ActionWheel.choose(p, UUID.randomUUID(), "default"), "foreign token");
            h.assertTrue(
                    ActionWheel.choose(p, offer.token(), "default"),
                    "foreign token invalidated current offer");
            offer = ActionWheel.offer(p, null);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(!ActionWheel.choose(p, offer.token(), "default"), "controller switched");
            var entity = placed(h, "rio", p);
            offer = ActionWheel.offer(p, entity);
            h.getLevel().removeBlock(entity.getBlockPos(), false);
            h.assertTrue(
                    !ActionWheel.choose(p, offer.token(), "sakurono_rio"), "placed target removed");
        } finally {
            h.getLevel()
                    .removePlayerImmediately(
                            p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = ActionWheel.LIFETIME + 60)
    public static void actionOfferExpires(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, doll("rio"));
        var offer = ActionWheel.offer(p, null);
        h.runAtTickTime(
                ActionWheel.LIFETIME + 2,
                () -> {
                    try {
                        h.assertTrue(
                                !ActionWheel.choose(p, offer.token(), "sakurono_rio"),
                                "expired offer accepted");
                    } finally {
                        h.getLevel()
                                .removePlayerImmediately(
                                        p,
                                        net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                    }
                    h.succeed();
                });
    }
}
