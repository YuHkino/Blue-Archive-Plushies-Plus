package dev.bapp;

import com.google.gson.JsonParser;
import dev.bapp.core.Bond;
import dev.bapp.core.Press;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.gameevent.GameEvent;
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

    private static SewingMenu station(GameTestHelper h, Player player) {
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION.get());
        var at = h.absolutePos(pos);
        player.setPos(at.getCenter());
        return new SewingMenu(
                1, player.getInventory(), ContainerLevelAccess.create(h.getLevel(), at));
    }

    private static int code(String id, int count) {
        return SewingMenu.button(RoleLifecycle.designs().indexOf(id), count);
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void sewingPayment(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = station(h, player);
        var inventory = player.getInventory();
        var paper = new ItemStack(Bapp.PATTERN.get(), 2);
        inventory.setItem(0, paper);
        int learn = code("hina", 0);
        h.assertTrue(!menu.clickMenuButton(player, code("hina", 1)), "unlearned");
        h.assertTrue(
                !menu.clickMenuButton(player, code("hoshino-classic", 0)) && paper.getCount() == 2,
                "no bypass");
        h.assertTrue(
                menu.clickMenuButton(player, learn)
                        && !menu.clickMenuButton(player, learn)
                        && paper.getCount() == 1
                        && Patterns.known(player, "hina"),
                "single payment");
        var wool = new ItemStack(Items.RED_WOOL, 4);
        inventory.setItem(1, wool);
        inventory.setItem(2, new ItemStack(Items.STRING, 7));
        h.assertTrue(
                !menu.clickMenuButton(player, code("hina", 2))
                        && wool.getCount() == 4
                        && inventory.getItem(2).getCount() == 7,
                "atomic refusal");
        inventory.getItem(2).grow(1);
        h.assertTrue(
                menu.clickMenuButton(player, code("hina", 2))
                        && wool.isEmpty()
                        && inventory.countItem(Items.STRING) == 0
                        && inventory.countItem(Bapp.PLUSHIES.get("hina").get()) == 2
                        && Patterns.collected(player, "hina"),
                "batch sewing");
        h.assertTrue(
                menu.clickMenuButton(player, code("beena", 0)) && paper.isEmpty(), "paper variant");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void sewingGuards(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = station(h, player);
        var inventory = player.getInventory();
        Patterns.learn(player, "hina");
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(0, new ItemStack(Items.BLUE_WOOL, 64));
        inventory.setItem(1, new ItemStack(Items.STRING, 64));
        int make = code("hina", 1);
        h.assertTrue(
                !menu.clickMenuButton(player, make) && inventory.getItem(1).getCount() == 64,
                "full inventory");
        inventory.setItem(2, ItemStack.EMPTY);
        h.assertTrue(
                !menu.clickMenuButton(h.makeMockPlayer(GameType.CREATIVE), make)
                        && !menu.clickMenuButton(player, -1)
                        && !menu.clickMenuButton(player, Integer.MAX_VALUE),
                "sender and bounds");
        h.setBlock(new BlockPos(1, 1, 1), Blocks.AIR);
        h.assertTrue(
                !menu.clickMenuButton(player, make) && inventory.getItem(0).getCount() == 64,
                "removed station");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void sewingPrices(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.CREATIVE);
        var menu = station(h, player);
        var packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(SewingMenu.snapshot()));
        try {
            var copy = SewingMenu.client(1, player.getInventory(), packet);
            h.assertTrue(copy.prices.equals(menu.prices), "wire roundtrip");
        } finally {
            packet.release();
        }
        h.assertTrue(
                menu.clickMenuButton(player, code("hoshino-classic", 16))
                        && player.getInventory()
                                        .countItem(Bapp.PLUSHIES.get("hoshino-classic").get())
                                == 16,
                "creative batch");
        var box = new ItemStack(Items.WHITE_WOOL, 2);
        box.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        h.assertTrue(
                !menu.prices.forId("hina").pay(List.of(box, new ItemStack(Items.STRING, 4)), true)
                        && box.getCount() == 2,
                "protected inventory");
        SewingMenu.reload(h.getLevel().getServer());
        h.assertTrue(
                !menu.stillValid(player) && !menu.clickMenuButton(player, code("hina", 1)),
                "stale menu");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void pressPatterns(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var stack = new ItemStack(Bapp.PLUSHIES.get("mutsuki").get());
        h.setBlock(pos, Block.byItem(stack.getItem()));
        var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        doll.store(stack);
        h.useBlock(pos, player);
        h.assertTrue(!Patterns.known(player, "mutsuki-ii"), "wrong catalyst");
        doll.refresh(player.getUUID(), false, h.getLevel().getGameTime());
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FIREWORK_ROCKET));
        h.useBlock(pos, player);
        h.assertTrue(
                Patterns.known(player, "mutsuki-ii") && player.getOffhandItem().getCount() == 1,
                "press catalyst");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        VariantUnlocks.press(player, "ayane", false);
        VariantUnlocks.press(player, "hoshino", false);
        h.assertTrue(
                !Patterns.known(player, "hoshino-classic") && Patterns.known(player, "ayane-ii"),
                "map and silence");
        VariantUnlocks.press(player, "hoshino", true);
        player.isInPowderSnow = true;
        VariantUnlocks.press(player, "koyuki", false);
        h.assertTrue(
                Patterns.known(player, "hoshino-classic") && Patterns.known(player, "koyuki-ice"),
                "music and snow");
        var all =
                JsonParser.parseString(
                                """
                {"trigger":"press","match":"all","conditions":["offhand","music"],"item":"minecraft:map"}
                """)
                        .getAsJsonObject();
        var press = VariantRules.parse("test", "ayane", all, 2).press();
        h.assertTrue(press.matches(player, true) && !press.matches(player, false), "v2 conditions");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void travelPatterns(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var role = "hoshino-wandering";
        for (String biome : List.of("plains", "plains", "desert")) {
            VariantUnlocks.visit(player, role, ResourceLocation.withDefaultNamespace(biome));
        }
        h.assertTrue(!Patterns.known(player, role), "unique visits");
        VariantUnlocks.visit(player, role, ResourceLocation.withDefaultNamespace("forest"));
        h.assertTrue(
                Patterns.known(player, role) && !Patterns.data(player).contains("biomes/" + role),
                "visit cleanup");
        var aru = new ItemStack(Bapp.PLUSHIES.get("aru").get());
        VariantUnlocks.held(player, aru, 65);
        h.assertTrue(!Patterns.known(player, "aru-shocked"), "outside radius");
        VariantUnlocks.held(player, aru, 64);
        h.assertTrue(Patterns.known(player, "aru-shocked"), "inclusive radius");
        var event =
                VariantRules.parse(
                                "test",
                                "yuuka",
                                JsonParser.parseString(
                                                """
            {"trigger":"event","action":"ride","value":"minecart"}
            """)
                                        .getAsJsonObject(),
                                3)
                        .event();
        var yuuka = new ItemStack(Bapp.PLUSHIES.get("yuuka").get());
        player.setItemInHand(InteractionHand.OFF_HAND, yuuka);
        VariantUnlocks.tick(player);
        h.assertTrue(
                !event.sampled(player, yuuka) && !Patterns.known(player, "yuuka-motors"),
                "on foot");
        player.startRiding(EntityType.MINECART.create(h.getLevel()), true);
        VariantUnlocks.tick(player);
        h.assertTrue(
                event.sampled(player, yuuka) && Patterns.known(player, "yuuka-motors"),
                "minecart v1 and v3");
        player.stopRiding();
        var restored = h.makeMockPlayer(GameType.SURVIVAL);
        String key = ServerPlayer.PERSISTED_NBT_TAG;
        restored.getPersistentData().put(key, player.getPersistentData().getCompound(key).copy());
        h.assertTrue(
                Patterns.known(restored, role) && Patterns.known(restored, "yuuka-motors"),
                "persisted key");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void noteDiscovery(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var item = Bapp.PLUSHIES.get("hoshino").get();
        h.setBlock(pos, Block.byItem(item));
        var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        doll.store(new ItemStack(item));
        Runnable note =
                () ->
                        h.getLevel()
                                .gameEvent(
                                        player,
                                        GameEvent.NOTE_BLOCK_PLAY,
                                        h.absolutePos(pos.below()));
        h.getLevel().gameEvent(player, GameEvent.BLOCK_PLACE, h.absolutePos(pos));
        h.runAfterDelay(4, note);
        // GameTest keys scheduled callbacks by identity. Reusing note would replace tick four.
        h.runAfterDelay(8, note::run);
        h.runAfterDelay(
                12,
                () -> {
                    h.assertTrue(
                            Music.at(h.getLevel(), doll.getBlockPos()).beat() == 0, "two notes");
                    note.run();
                    h.useBlock(pos, player);
                    h.assertTrue(Patterns.known(player, "hoshino-classic"), "note event to press");
                    h.succeed();
                });
    }
}
