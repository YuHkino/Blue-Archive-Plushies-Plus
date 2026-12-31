package dev.bapp;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class LocateTests {
    @GameTest(template = "empty")
    public static void networkBoundaries(GameTestHelper h) {
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            for (int length : new int[] {32, 33, 128}) {
                var marker = new CompanionLocate.Marker(0, 0, BlockPos.ZERO, "a".repeat(length));
                var packet =
                        new CompanionLocate(
                                true,
                                UUID.randomUUID().toString(),
                                "placed",
                                "test:" + "d".repeat(256),
                                java.util.List.of(marker));
                CompanionLocate.CODEC.encode(buf, packet);
                h.assertTrue(
                        packet.equals(CompanionLocate.CODEC.decode(buf)) && !buf.isReadable(),
                        "locator boundary");
            }
            var mail = new TabletAction("claim", UUID.randomUUID().toString(), "", "", 0, 17);
            TabletAction.CODEC.encode(buf, mail);
            var reply = TabletItem.Progress.Reply.DONE;
            h.assertTrue(
                    mail.equals(TabletAction.CODEC.decode(buf))
                            && mail.expects(reply, 17)
                            && !mail.expects(reply, 16)
                            && !mail.expects(TabletItem.Progress.Reply.MAIL, 17),
                    "stale mail reply");
            var page =
                    TabletItem.Progress.snapshot(
                                    h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),
                                    reply)
                            .correlated(17);
            TabletItem.Progress.CODEC.encode(buf, page);
            h.assertTrue(
                    TabletItem.Progress.CODEC.decode(buf).cursor().request() == 17
                            && !buf.isReadable(),
                    "mail echo");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void locatorInventoryAndReturn(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        try {
            var level = h.getLevel();
            p.setPos(h.absolutePos(new BlockPos(1, 1, 1)).getCenter());
            var toy = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(p, toy);
            String id = Companions.id(toy).toString();
            h.assertTrue(CompanionLocate.start(p, id) == null, "started without tablet");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
            h.assertTrue(
                    CompanionLocate.start(p, UUID.randomUUID().toString()) == null,
                    "accepted foreign UUID");
            p.setItemInHand(InteractionHand.OFF_HAND, toy);
            var session = CompanionLocate.start(p, id);
            long now = level.getGameTime();
            h.assertTrue(
                    session != null && CompanionLocate.start(p, id) == null,
                    "request throttling failed");
            h.assertTrue(
                    session.valid(p, now + 1199) && !session.valid(p, now + 1200),
                    "wrong lifetime");
            h.assertTrue(
                    session.refresh(p, now).state().equals("inventory")
                            && session.refresh(p, now + 10).state().equals("inventory"),
                    "already held should stay visible");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            var same = new ItemStack(toy.getItem());
            Companions.sewn(p, same);
            p.getInventory().setItem(12, same);
            h.assertTrue(
                    session.refresh(p, now + 20).state().equals("missing"), "matched wrong serial");
            p.getInventory().setItem(20, toy);
            h.assertTrue(
                    session.refresh(p, now + 30).state().equals("found"),
                    "return was not acknowledged");
        } finally {
            h.getLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void locatorNearbyCarrier(GameTestHelper h) {
        var level = h.getLevel();
        var owner = h.makeMockServerPlayerInLevel();
        var carrier = h.makeMockServerPlayerInLevel();
        try {
            var center = h.absolutePos(new BlockPos(1, 1, 1)).getCenter();
            owner.setPos(center);
            carrier.setPos(center.add(3, 0, 0));
            var toy = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(owner, toy);
            carrier.getInventory().setItem(14, toy);
            var session = new CompanionLocate.Session(Companions.id(toy), level);
            long now = level.getGameTime();
            var result = session.refresh(owner, now);
            h.assertTrue(
                    result.state().equals("held")
                            && result.markers().getFirst().entityId() == carrier.getId(),
                    "wrong nearby carrier");
            carrier.setPos(center.add(65, 0, 0));
            h.assertTrue(
                    session.refresh(owner, now + 10).state().equals("missing"),
                    "distant carrier exposed");
        } finally {
            level.removePlayerImmediately(carrier, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void locatorTracksWorldTargets(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        try {
            p.setPos(pos.getCenter().add(0, 0, 1));
            var item = Bapp.PLUSHIES.get("hina").get();
            var toy = new ItemStack(item);
            Companions.sewn(p, toy);
            var session = new CompanionLocate.Session(Companions.id(toy), level);
            long now = level.getGameTime();
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            var barrel = (Container) level.getBlockEntity(pos);
            barrel.setItem(12, toy);
            var result = session.refresh(p, now);
            h.assertTrue(
                    result.state().equals("container")
                            && result.markers().getFirst().pos().equals(pos),
                    "container was not located");
            barrel.removeItemNoUpdate(12);
            h.assertTrue(
                    session.refresh(p, now + 10).markers().isEmpty(),
                    "stale container still highlighted");
            level.setBlockAndUpdate(pos, item.getBlock().defaultBlockState());
            item.getBlock().setPlacedBy(level, pos, item.getBlock().defaultBlockState(), p, toy);
            h.assertTrue(
                    session.refresh(p, now + 20).state().equals("placed"), "missed placed plush");
            // GameTest's server player is creative: placement gives the held copy a new UUID.
            var placed = ((PlushEntity) level.getBlockEntity(pos)).takeCopy();
            h.assertTrue(
                    session.serial.equals(Companions.id(placed))
                            && !session.serial.equals(Companions.id(toy)),
                    "creative copy retained the placed UUID");
            level.removeBlock(pos, false);
            var drop =
                    new ItemEntity(
                            level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, placed);
            level.addFreshEntity(drop);
            try {
                var reply = session.refresh(p, now + 30);
                h.assertTrue(
                        reply.state().equals("drop")
                                && reply.markers().getFirst().entityId() == drop.getId(),
                        "wrong drop entity: " + reply);
                p.setPos(pos.getCenter().add(65, 0, 0));
                h.assertTrue(
                        session.refresh(p, now + 40).markers().isEmpty(), "out-of-range marker");
            } finally {
                drop.discard();
            }
        } finally {
            level.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeCopiesWithRegistrationOff(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var frame =
                new net.minecraft.world.entity.decoration.ItemFrame(
                        level, pos, net.minecraft.core.Direction.NORTH);
        boolean previous = CompanionEvents.registrationAllowed();
        try {
            player.setPos(pos.getCenter());
            var item = Bapp.PLUSHIES.get("hina").get();
            var blockToy = new ItemStack(item);
            var frameToy = new ItemStack(item);
            Companions.sewn(player, blockToy);
            Companions.sewn(player, frameToy);
            var blockId = Companions.id(blockToy);
            var frameId = Companions.id(frameToy);
            var registry = CompanionLedger.get(level).registry;
            int before = registry.size();
            CompanionEvents.REGISTER.set(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, blockToy);
            var state = item.getBlock().defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            item.getBlock().setPlacedBy(level, pos, state, player, blockToy);
            var placed = ((PlushEntity) level.getBlockEntity(pos)).takeCopy();
            h.assertTrue(
                    blockId.equals(Companions.id(placed))
                            && registry.matches(placed)
                            && DollKind.standard(player.getMainHandItem()),
                    "creative block copy bypassed registration");
            player.setItemInHand(InteractionHand.OFF_HAND, frameToy);
            level.addFreshEntity(frame);
            FramePlacement.interact(
                    new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent
                            .EntityInteract(player, InteractionHand.OFF_HAND, frame));
            h.assertTrue(
                    frameId.equals(Companions.id(frame.getItem()))
                            && registry.matches(frame.getItem())
                            && DollKind.standard(player.getOffhandItem()),
                    "creative frame copy bypassed registration");
            h.assertTrue(
                    before == registry.size()
                            && Companions.records(player).getAllKeys().size() == 2
                            && Companions.registered(player, blockId)
                            && Companions.registered(player, frameId),
                    "registration disabled: changed existing profiles or minted extra ones");
        } finally {
            CompanionEvents.REGISTER.set(previous);
            frame.discard();
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void locatorEnderChestAndFrame(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var frame =
                new net.minecraft.world.entity.decoration.ItemFrame(
                        level, pos, net.minecraft.core.Direction.NORTH);
        try {
            player.setPos(pos.getCenter());
            var toy = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(player, toy);
            var session = new CompanionLocate.Session(Companions.id(toy), level);
            long now = level.getGameTime();
            player.getEnderChestInventory().setItem(2, toy);
            h.assertTrue(
                    session.refresh(player, now).state().equals("ender"),
                    "ender chest not reported");
            player.getEnderChestInventory().removeItemNoUpdate(2);
            player.setItemInHand(InteractionHand.OFF_HAND, toy);
            level.addFreshEntity(frame);
            FramePlacement.interact(
                    new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent
                            .EntityInteract(player, InteractionHand.OFF_HAND, frame));
            h.assertTrue(
                    session.serial.equals(Companions.id(frame.getItem()))
                            && !session.serial.equals(Companions.id(toy))
                            && session.refresh(player, now + 10).state().equals("frame"),
                    "creative wall frame identity");
            var stale = frame.getItem().copy();
            CompanionLedger.get(level)
                    .safety
                    .hold(session.serial.toString(), "duplicate_inventory");
            h.assertTrue(
                    !frame.getItem().isEmpty() && !ServiceDesk.permitted(player, stale),
                    "unsafe frame");
        } finally {
            frame.discard();
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }
}
