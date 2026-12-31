package dev.bapp;

import dev.bapp.core.Bond;
import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.gametest.GameTestDontPrefix;
import net.minecraftforge.gametest.GameTestHolder;

/** Compiled only for the isolated Forge test server. */
@GameTestHolder(value = Bapp.ID, namespace = Bapp.ID)
@GameTestDontPrefix
public final class ForgeSmokeTests {
    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID, name);
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void registration(GameTestHelper test) {
        var doll = BuiltInRegistries.BLOCK.get(id("hina"));
        var tablet = new ItemStack(BuiltInRegistries.ITEM.get(id("schale_tablet")));
        test.assertTrue(!tablet.isEmpty() && tablet.getMaxStackSize() == 1, "tablet registration");
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, doll);
        test.assertTrue(
                !test.getBlockState(pos).isAir()
                        && test.getBlockState(pos).is(doll)
                        && doll.asItem() == BuiltInRegistries.ITEM.get(id("hina")),
                "placed doll");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void identityRoundTrip(GameTestHelper test) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(id("hina")));
        var serial = UUID.randomUUID();
        var owner = UUID.randomUUID();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> {
                    tag.putUUID(CompanionIdentity.SERIAL, serial);
                    tag.putUUID(CompanionIdentity.HOLDER, owner);
                });
        CompanionIdentity.protect(stack);
        var lookup = test.getLevel().registryAccess();
        var restored = ItemStack.parse(lookup, stack.save(lookup)).orElseThrow();
        test.assertTrue(
                serial.equals(CompanionIdentity.read(restored, CompanionIdentity.SERIAL))
                        && owner.equals(CompanionIdentity.read(restored, CompanionIdentity.HOLDER))
                        && restored.getMaxStackSize() == 1
                        && restored.has(DataComponents.FIRE_RESISTANT),
                "component round trip");
        var row = CompanionIdentity.entry(owner, "hina");
        test.assertTrue(
                CompanionIdentity.matches(row, owner, "hina")
                        && !CompanionIdentity.matches(row, serial, "hina"),
                "owner mismatch");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void sharedRules(GameTestHelper test) {
        test.assertTrue(Bond.add(Bond.MAX, 1) == Bond.MAX && Bond.add(1, -2) == 0, "bond limits");
        var pressed = new Press(0, -1);
        test.assertTrue(pressed.holding() && pressed.squash(10, 0).height() < 1, "press");
        var released = pressed.stopping(10);
        test.assertTrue(
                !released.holding()
                        && released.squash(11 + Press.RELEASE_TICKS, 0).equals(Press.REST),
                "release");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void profile(GameTestHelper test) throws Exception {
        try (var stream =
                Bapp.class.getResourceAsStream("/assets/" + Bapp.ID + "/profiles/hina.json")) {
            var profile =
                    StudentCatalog.profile(
                            StudentCatalog.read(stream), StudentCatalog.Profile.EMPTY);
            test.assertTrue(
                    profile.fields().stream().anyMatch(field -> field.id().equals("club")),
                    "student club");
        }
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void originalStack(GameTestHelper h) {
        var block = BuiltInRegistries.BLOCK.get(id("hina"));
        var stack = new ItemStack(block);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Original"));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("test", 42));
        var expected = stack.copy();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter().add(0, .5, 0), Direction.UP, base, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(h.getBlockState(pos).is(block) && stack.isEmpty(), "placement");

        var level = h.getLevel();
        var absolute = h.absolutePos(pos);
        var doll = (PlushEntity) level.getBlockEntity(absolute);
        var saved = doll.saveWithoutMetadata(level.registryAccess());
        var restored = new PlushEntity(absolute, doll.getBlockState());
        restored.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(ItemStack.matches(expected, restored.copy()), "component persistence");
        var drops = Block.getDrops(doll.getBlockState(), level, absolute, restored);
        h.assertTrue(
                drops.size() == 1 && ItemStack.matches(expected, drops.getFirst()),
                "original drop");
        player.setShiftKeyDown(true);
        h.useBlock(pos, player);
        h.assertTrue(
                h.getBlockState(pos).isAir()
                        && player.getInventory().items.stream()
                                        .filter(item -> ItemStack.matches(expected, item))
                                        .count()
                                == 1,
                "retrieve exactly one");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void allDesigns(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var source = h.makeMockPlayer(GameType.SURVIVAL);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter().add(0, .5, 0), Direction.UP, base, false);
        var registry = level.registryAccess();
        try (var input = Bapp.class.getResourceAsStream("/bapp/plushies.json")) {
            var catalogue = StudentCatalog.read(input);
            h.assertTrue(!RoleLifecycle.designs().isEmpty(), "empty creative catalogue");
            for (String role : catalogue.keySet()) {
                var block = BuiltInRegistries.BLOCK.get(id(role));
                var item = BuiltInRegistries.ITEM.get(id(role));
                h.assertTrue(
                        block instanceof PlushBlock
                                && item instanceof PlushItem
                                && item == block.asItem(),
                        role);
                h.assertTrue(
                        RoleLifecycle.active(role) == RoleLifecycle.designs().contains(role),
                        role + " visibility");
                var pair = new ItemStack(item, 2);
                source.setItemInHand(InteractionHand.MAIN_HAND, pair);
                pair.useOn(new UseOnContext(source, InteractionHand.MAIN_HAND, hit));
                h.assertTrue(
                        pair.getCount() == 1 && h.getBlockState(pos).is(block),
                        role + " placement");
                var doll = (PlushEntity) level.getBlockEntity(h.absolutePos(pos));
                var restored = new PlushEntity(doll.getBlockPos(), doll.getBlockState());
                restored.loadWithComponents(doll.saveWithoutMetadata(registry), registry);
                h.assertTrue(restored.readable() && restored.copy().is(item), role + " reload");
                level.removeBlock(h.absolutePos(pos), false);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void interaction(GameTestHelper h) {
        var level = h.getLevel();
        var pos = new BlockPos(1, 1, 1);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(id("hina")), 2);
        player.setItemInHand(hand, stack);
        stack.use(level, player, hand);
        h.assertTrue(PlushItem.squeezing(player, hand) && stack.getCount() == 2, "hold");
        player.stopUsingItem();
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, BuiltInRegistries.BLOCK.get(id("hina")));
        var doll = (PlushEntity) level.getBlockEntity(h.absolutePos(pos));
        doll.store(stack);
        player.setItemInHand(hand, ItemStack.EMPTY);
        h.useBlock(pos, player);
        var now = level.getGameTime();
        var other = UUID.randomUUID();
        h.assertTrue(doll.press().holding() && !doll.begin(other, now), "exclusive press");
        doll.refresh(other, false, now);
        h.assertTrue(doll.press().holding(), "foreign release");
        h.assertTrue(
                !doll.getUpdateTag(level.registryAccess()).contains("stack")
                        && !doll.saveWithoutMetadata(level.registryAccess()).contains("press"),
                "press isolation");
        h.runAfterDelay(5, () -> doll.refresh(player.getUUID(), true, level.getGameTime()));
        h.runAfterDelay(11, () -> h.assertTrue(doll.press().holding(), "renew"));
        h.runAfterDelay(
                17,
                () -> {
                    h.assertTrue(!doll.press().holding(), "automatic release");
                    doll.begin(other, level.getGameTime());
                    doll.refresh(other, false, level.getGameTime());
                    h.assertTrue(!doll.press().holding(), "release");
                    h.succeed();
                });
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void supportAndRotation(GameTestHelper h) {
        var pos = new BlockPos(1, 1, 1);
        var base = h.absolutePos(pos.below());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var block = BuiltInRegistries.BLOCK.get(id("hina"));
        var stack = new ItemStack(block, 16);
        h.assertTrue(
                stack.getMaxStackSize() == 16
                        && ((PlushItem) stack.getItem()).getEquipmentSlot() == EquipmentSlot.HEAD,
                "ordinary stack and head slot");
        player.setItemInHand(hand, stack);
        var hit = new BlockHitResult(base.getCenter(), Direction.UP, base, false);
        var use = new UseOnContext(player, hand, hit);
        var slab = Blocks.OAK_SLAB.defaultBlockState();
        h.setBlock(pos.below(), slab.setValue(SlabBlock.WATERLOGGED, true));
        stack.useOn(use);
        h.assertTrue(h.getBlockState(pos).isAir() && stack.getCount() == 16, "wet slab");
        h.setBlock(pos.below(), slab);
        for (int i = 0; i < 16; i++) {
            player.setYRot(22.5f * i);
            stack.useOn(use);
            var state = h.getBlockState(pos);
            h.assertTrue(
                    state.is(block)
                            && state.getValue(PlushBlock.LOWERED)
                            && state.getValue(PlushBlock.ROTATION) == i,
                    "slab rotation " + i);
            if (i < 15) h.getLevel().removeBlock(h.absolutePos(pos), false);
        }
        h.assertTrue(stack.isEmpty(), "one per placement");
        h.setBlock(pos.below(), Blocks.STONE);
        h.assertTrue(!h.getBlockState(pos).getValue(PlushBlock.LOWERED), "height change");
        h.setBlock(pos.below(), Blocks.AIR);
        h.assertTrue(h.getBlockState(pos).isAir(), "lost support");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void safeRecovery(GameTestHelper h) {
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var base = h.absolutePos(pos.below());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var block = BuiltInRegistries.BLOCK.get(id("hina"));
        var stack = new ItemStack(block);
        player.setItemInHand(hand, stack);
        var hit = new BlockHitResult(base.getCenter(), Direction.UP, base, false);
        stack.useOn(new UseOnContext(player, hand, hit.withDirection(Direction.NORTH)));
        h.assertTrue(stack.getCount() == 1 && h.getBlockState(pos).isAir(), "wall");
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> tag.putUUID(CompanionIdentity.SERIAL, UUID.randomUUID()));
        stack.useOn(new UseOnContext(player, hand, hit));
        h.assertTrue(stack.getCount() == 1 && h.getBlockState(pos).isAir(), "no ledger");
        h.setBlock(pos, block);
        var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        var lookup = h.getLevel().registryAccess();
        var tag = new CompoundTag();
        tag.put("stack", new ItemStack(Blocks.STONE).save(lookup));
        doll.loadWithComponents(tag, lookup);
        h.assertTrue(
                !doll.readable()
                        && doll.copy().isEmpty()
                        && tag.get("stack").equals(doll.saveWithoutMetadata(lookup).get("stack")),
                "preserve invalid stack");
        player.setItemInHand(hand, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        player.setShiftKeyDown(true);
        h.useBlock(pos, player);
        h.assertTrue(h.getBlockState(pos).is(block), "invalid stack not claimable");
        doll.store(new ItemStack(block));
        h.useBlock(pos, player);
        h.assertTrue(
                h.getBlockState(pos).isAir() && player.getOffhandItem() == stack,
                "offhand untouched");
        h.succeed();
    }
}
