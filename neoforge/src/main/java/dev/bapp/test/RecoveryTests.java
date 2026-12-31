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
    @GameTest(template = "empty")
    public static void partnerReplyCorrelation(GameTestHelper h) {
        String id = UUID.randomUUID().toString();
        var request = new PartnerDelete("confirm", id, UUID.randomUUID().toString(), 42);
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            PartnerDelete.CODEC.encode(buf, request);
            var decoded = PartnerDelete.CODEC.decode(buf);
            var wait = new PartnerDelete.Waiting(decoded, 100);
            h.assertTrue(
                    decoded.equals(request)
                            && !wait.expired(10099)
                            && wait.expired(10100)
                            && wait.accepts(new PartnerDelete("failed", id, "", 42))
                            && wait.accepts(new PartnerDelete("released", id, "", 42))
                            && !wait.accepts(new PartnerDelete("released", id, "", 41))
                            && !wait.accepts(new PartnerDelete("released", "other", "", 42))
                            && !wait.accepts(new PartnerDelete("erased", id, "", 42)),
                    "misrouted partner reply");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void malformedIdentity(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, stack);
        net.minecraft.world.item.component.CustomData.update(
                DataComponents.CUSTOM_DATA, stack, t -> t.putInt(Bapp.ID + ":holder", 0));
        stack.getItem().inventoryTick(stack, h.getLevel(), p, 0, false);
        h.assertTrue(
                !ServiceDesk.permitted(p, stack)
                        && stack.getCount() == 1
                        && !Companions.adopt(p, stack),
                "invalid holder accepted");
        h.succeed();
    }

    private static void loss(
            GameTestHelper h, net.minecraft.world.entity.player.Player owner, ItemStack original) {
        Companions.sewn(owner, original);
        var pos = h.absolutePos(new BlockPos(1, 1, 1)).getCenter();
        var drop = new ItemEntity(h.getLevel(), pos.x, pos.y, pos.z, original.copy());
        drop.discard();
        ServiceDesk.leave(new EntityLeaveLevelEvent(drop, h.getLevel()));
        h.assertTrue(
                !ServiceDesk.of(owner).snapshot(owner).getFirst().contains("ticket"),
                "unverified claim exposed");
    }

    public static boolean deposit(
            net.minecraft.world.entity.player.Player player,
            ItemStack item,
            net.minecraft.world.phys.Vec3 pos) {
        var level = (net.minecraft.server.level.ServerLevel) player.level();
        var ledger = CompanionLedger.get(level);
        var drop = new ItemEntity(level, pos.x, pos.y, pos.z, item);
        return ledger.desk.deposit(drop, player.getUUID()) && drop.isRemoved();
    }

    @GameTest(template = "empty")
    public static void exclusivePhysicalParcel(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var original = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        loss(h, p, original);
        var ledger = CompanionLedger.get(h.getLevel());
        var desk = ledger.desk;
        var serial = Companions.id(original);
        h.assertTrue(deposit(p, original.copy(), p.position()), "physical parcel lost");
        String ticket = desk.snapshot(p).getFirst().getString("ticket");
        h.assertTrue(!deposit(p, original.copy(), p.position()), "second parcel accepted");
        h.assertTrue(
                desk.handle(p, ticket, "claim")
                        && !desk.handle(p, ticket, "claim")
                        && serial.equals(Companions.id(p.getMainHandItem())),
                "single-use parcel lost");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void lossChecksPhysicalStorage(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var original = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        loss(h, p, original);
        var ledger = CompanionLedger.get(h.getLevel());
        var desk = ledger.desk;
        var id = Companions.id(original).toString();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var box = new ItemStack(Blocks.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(original)));
        h.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (Container) h.getLevel().getBlockEntity(pos);
        barrel.setItem(0, box);
        h.assertTrue(
                new CompanionSearch(h.getLevel(), Companions.id(original)).near(pos, 2),
                "nested container ignored");
        barrel.removeItemNoUpdate(0);
        p.getEnderChestInventory().setItem(1, original);
        h.assertTrue(CompanionSearch.carried(p, id), "ender chest ignored");
        p.getEnderChestInventory().removeItemNoUpdate(1);
        p.containerMenu.setCarried(original);
        h.assertTrue(CompanionSearch.carried(p, id), "cursor ignored");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(
                !desk.snapshot(p).getFirst().contains("ticket") && !ledger.reserved(id),
                "unexpected parcel");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void detachedReturnsAreExclusive(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var original = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, original);
        var level = h.getLevel();
        var ledger = CompanionLedger.get(level);
        var first = new ItemEntity(level, 0, 0, 0, original.copy());
        first.setThrower(q);
        var second = new ItemEntity(level, 0, 0, 0, original.copy());
        h.assertTrue(
                ServiceDesk.owner(first).equals(p.getUUID())
                        && !ledger.recover(first, q.getUUID(), "void"),
                "thrower replaced holder");
        h.assertTrue(
                ledger.recover(first, p.getUUID(), "void")
                        && !ledger.recover(second, p.getUUID(), "void")
                        && !ledger.desk.deposit(second, p.getUUID())
                        && !Companions.release(p, Companions.id(original)),
                "double booking or destructive escrow");
        var snapshot = ledger.save(new CompoundTag(), level.registryAccess());
        snapshot.getCompound("identities").remove(ServiceDesk.key(original));
        new CompanionLedger(snapshot).deliver(p);
        h.assertTrue(p.getMainHandItem().isEmpty(), "stale pending delivered");
        ledger.deliver(p);
        ledger.deliver(p);
        h.assertTrue(
                ItemStack.matches(original, p.getMainHandItem())
                        && p.getInventory().getItem(1).isEmpty(),
                "return was not single-use");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void searchDoesNotOpenLoot(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel =
                (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                        level.getBlockEntity(pos);
        var cart =
                new net.minecraft.world.entity.vehicle.MinecartChest(
                        level, pos.getX(), pos.getY(), pos.getZ());
        var loot = net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON;
        barrel.setLootTable(loot);
        cart.setLootTable(loot);
        var search = new CompanionSearch(level, UUID.randomUUID());
        search.find((Container) cart);
        search.find((Container) barrel);
        h.assertTrue(
                barrel.getLootTable() == loot && cart.getLootTable() == loot,
                "search unpacked loot");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void placementBlocksRecovery(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var item = Bapp.PLUSHIES.get("hina").get();
        var original = new ItemStack(item);
        loss(h, p, original);
        var level = h.getLevel();
        var ledger = CompanionLedger.get(level);
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, item.getBlock().defaultBlockState());
        ((PlushEntity) level.getBlockEntity(pos)).store(original);
        h.assertTrue(!Companions.adopt(q, original.copy()), "placed original superseded");
        level.removeBlock(pos, false);
        h.assertTrue(
                !ledger.presence.anchored(level, Companions.id(original)), "removed anchor stuck");
        h.succeed();
    }
}
