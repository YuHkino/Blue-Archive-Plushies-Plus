package dev.bapp;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.ItemStackHandler;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class TransferTests {
    private static ItemStack toy(Player player) {
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(player, stack);
        return stack;
    }

    @GameTest(template = "empty")
    public static void handlerIsReadOnlyAndBounded(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = toy(p);
        var inner = new ItemStack(Items.SHULKER_BOX);
        inner.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(item)));
        var handler =
                new ItemStackHandler(2) {
                    @Override
                    public ItemStack extractItem(int slot, int count, boolean simulate) {
                        throw new AssertionError("probe tried to extract");
                    }
                };
        handler.setStackInSlot(1, inner);
        var probe = new CompanionSearch(h.getLevel(), Companions.id(item)).probe;
        h.assertTrue(
                ItemStack.matches(item, probe.handler(handler, 0)) && !probe.incomplete(),
                "nested handler ignored");
        var broken =
                new ItemStackHandler(2) {
                    @Override
                    public ItemStack getStackInSlot(int slot) {
                        throw new IllegalStateException("offline");
                    }
                };
        h.assertTrue(
                probe.handler(broken, 0).isEmpty() && probe.incomplete(),
                "failed provider treated as empty");
        var limited = new StorageProbe(stack -> false);
        limited.handler(new ItemStackHandler(2050), 0);
        h.assertTrue(limited.incomplete(), "unbounded provider scanned");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mobEquipmentPreventsLossTicket(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = toy(p);
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1)).getCenter();
        var fox = EntityType.FOX.create(level);
        fox.setPos(pos);
        fox.setItemSlot(EquipmentSlot.MAINHAND, item);
        var zombie = EntityType.ZOMBIE.create(level);
        zombie.setItemSlot(EquipmentSlot.HEAD, item.copy());
        var search = new CompanionSearch(level, Companions.id(item));
        h.assertTrue(!search.find(zombie).isEmpty(), "zombie helmet omitted");
        level.addFreshEntity(fox);
        try {
            var drop = new ItemEntity(level, pos.x, pos.y, pos.z, item.copy());
            level.addFreshEntity(drop);
            drop.setItem(ItemStack.EMPTY);
            drop.discard();
            h.assertTrue(ServiceDesk.of(p).snapshot(p).isEmpty(), "mob pickup became a loss");
        } finally {
            fox.discard();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void unloadedAnchorSurvives(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = toy(p);
        var level = h.getLevel();
        var serial = Companions.id(item);
        var pos = new BlockPos(29123456, 80, 29123456);
        var frame = new ItemFrame(level, pos, Direction.NORTH);
        var presence = CompanionLedger.get(level).presence;
        presence.anchored(level, item, pos, frame);
        h.assertTrue(
                !level.hasChunkAt(pos)
                        && presence.anchored(level, serial)
                        && !level.hasChunkAt(pos),
                "probe loaded or erased an unloaded anchor");
        presence.removed(frame);
        h.assertTrue(!presence.anchored(level, serial), "destroyed frame still reserved");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void interruptedTransferIsEvidenceOnly(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = toy(p);
        var level = h.getLevel();
        var ledger = CompanionLedger.get(level);
        var pos = h.absolutePos(new BlockPos(1, 1, 1)).getCenter();
        var drop = new ItemEntity(level, pos.x, pos.y, pos.z, item);
        level.addFreshEntity(drop);
        drop.remove(Entity.RemovalReason.CHANGED_DIMENSION);
        String id = ServiceDesk.key(item);
        h.assertTrue(
                ledger.desk.status(id).equals("transit") && !ledger.reserved(id),
                "portal allowed restoration");
        var saved = ledger.save(new CompoundTag(), level.registryAccess());
        var restarted = new CompanionLedger(saved);
        restarted.returns.index(level.registryAccess());
        h.assertTrue(
                restarted.desk.status(id).equals("unknown")
                        && !restarted.desk.snapshot(p).getFirst().contains("ticket"),
                "restart generated a parcel");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void arrivalAcrossDimensions(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = toy(p);
        var level = h.getLevel();
        var ledger = CompanionLedger.get(level);
        var target = level.getServer().getLevel(Level.NETHER);
        h.assertTrue(ledger == CompanionLedger.get(target), "separate dimension ledger");
        var source = new ItemEntity(level, 0, 70, 0, item);
        source.remove(Entity.RemovalReason.CHANGED_DIMENSION);
        ledger.transit.leave(level, source, ledger);
        var destination = new ItemEntity(target, 0, 70, 0, item.copy());
        destination.setUUID(source.getUUID());
        ledger.desk.drops.watch(destination, destination.getItem(), p.getUUID());
        var row = ledger.desk.snapshot(p).getFirst();
        h.assertTrue(
                "minecraft:the_nether".equals(row.getString("world"))
                        && !row.contains("ticket")
                        && !ledger.reserved(ServiceDesk.key(item)),
                "arrival produced claim");
        h.succeed();
    }
}
