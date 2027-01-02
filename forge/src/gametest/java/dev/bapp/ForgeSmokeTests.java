package dev.bapp;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.bapp.core.Bond;
import dev.bapp.core.Dance;
import dev.bapp.core.FeedbackPolicy;
import dev.bapp.core.MotionClip;
import dev.bapp.core.MusicSources;
import dev.bapp.core.Press;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.TagKey;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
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
                com.mojang.logging.LogUtils.getLogger().info("BAPP_CONTENT_ROLE {}", role);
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
                });
        h.runAfterDelay(
                15,
                () ->
                        h.assertTrue(
                                doll.clock.beat() > 0 && doll.clock.stop() < 0, "clock started"));
        h.runAfterDelay(
                42,
                () -> {
                    h.assertTrue(doll.clock.stop() >= 0, "clock stopped");
                    h.succeed();
                });
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void partnerSewing(GameTestHelper h) {
        var world = h.getLevel();
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION.get());
        p.setPos(h.absolutePos(pos).getCenter());
        var inv = p.getInventory();
        var menu = new SewingMenu(2, inv, ContainerLevelAccess.create(world, h.absolutePos(pos)));
        var ledger = PartnerLedger.get(world);
        int before = ledger.size();
        int button = SewingMenu.PARTNER + RoleLifecycle.designs().indexOf("hina");
        h.assertTrue(!menu.clickMenuButton(p, button), "no free partner");
        Patterns.learn(p, "hina");
        inv.setItem(0, new ItemStack(Blocks.WHITE_WOOL, 2));
        inv.setItem(1, new ItemStack(Items.STRING, 3));
        h.assertTrue(
                !menu.clickMenuButton(p, button)
                        && inv.getItem(0).getCount() == 2
                        && ledger.size() == before,
                "failed sewing atomic");
        inv.getItem(1).grow(1);
        h.assertTrue(
                menu.clickMenuButton(p, button) && !menu.clickMenuButton(p, button), "one payment");
        var partner = inv.getItem(2);
        h.assertTrue(
                ledger.size() == before + 1
                        && ledger.matches(partner)
                        && partner.getMaxStackSize() == 1
                        && partner.has(DataComponents.FIRE_RESISTANT),
                "numbered and protected");
        h.assertTrue(
                p.getUUID().equals(CompanionIdentity.read(partner, CompanionIdentity.HOLDER)),
                "owner");
        h.assertTrue(partner.get(DataComponents.CUSTOM_DATA).contains(Bapp.ID + ":maker"), "maker");
        h.assertTrue(
                PartnerLedger.get(world.getServer().getLevel(Level.NETHER)) == ledger,
                "one ledger across dimensions");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void offhandRegistration(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = PartnerLedger.get(h.getLevel());
        int before = ledger.size();
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get(), 3);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Forge"));
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            inv.setItem(i, new ItemStack(Items.STONE));
        }
        h.assertTrue(
                !Partners.adopt(p) && stack.getCount() == 3 && ledger.size() == before,
                "full inventory");
        inv.setItem(4, ItemStack.EMPTY);
        h.assertTrue(Partners.adopt(p) && !Partners.adopt(p), "explicit once");
        var partner = p.getOffhandItem();
        h.assertTrue(
                inv.getItem(4).getCount() == 2
                        && Partners.standard(inv.getItem(4))
                        && ledger.matches(partner)
                        && partner.getHoverName().getString().equals("Forge")
                        && !partner.get(DataComponents.CUSTOM_DATA).contains(Bapp.ID + ":maker"),
                "split and preserve");
        var duplicate = partner.copy();
        inv.setItem(5, duplicate);
        h.assertTrue(!Partners.canPlace(h.getLevel(), p, partner), "duplicate in inventory");
        inv.setItem(5, ItemStack.EMPTY);
        var fake = partner.copy();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                fake,
                tag -> tag.putUUID(CompanionIdentity.HOLDER, UUID.randomUUID()));
        h.assertTrue(!ledger.matches(fake) && !Partners.standard(fake), "owner mismatch");
        var broken = partner.copy();
        CustomData.update(
                DataComponents.CUSTOM_DATA, broken, tag -> tag.remove(CompanionIdentity.SERIAL));
        h.assertTrue(
                !Partners.canPlace(h.getLevel(), p, broken)
                        && !Partners.standard(broken)
                        && ledger.size() == before + 1,
                "partial identity");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void partnerPlacement(GameTestHelper h) {
        var world = h.getLevel();
        var ledger = PartnerLedger.get(world);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter().add(0, .5, 0), Direction.UP, base, false);
        for (var mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            var p = h.makeMockPlayer(mode);
            var partner = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
            var id = Partners.id(partner);
            var copy = partner.copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, partner);
            partner.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
            var doll = (PlushEntity) world.getBlockEntity(h.absolutePos(pos));
            h.assertTrue(
                    partner.isEmpty()
                            && doll != null
                            && doll.validPlacement()
                            && id.equals(Partners.id(doll.copy())),
                    "one placed original " + mode);
            h.assertTrue(
                    !Partners.canPlace(world, p, copy)
                            && !doll.getUpdateTag(world.registryAccess()).contains("stack"),
                    "placed duplicate and sync privacy");
            var drops = Block.getDrops(h.getBlockState(pos), world, h.absolutePos(pos), doll);
            h.assertTrue(drops.size() == 1 && id.equals(Partners.id(drops.getFirst())), "one drop");
            if (p.getAbilities().instabuild) {
                h.assertTrue(
                        Partners.numbered(p.getMainHandItem())
                                && !id.equals(Partners.id(p.getMainHandItem())),
                        "creative block copy separated");
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            p.setShiftKeyDown(true);
            h.useBlock(pos, p);
            h.assertTrue(
                    !ledger.placed(id)
                            && h.getBlockState(pos).isAir()
                            && p.getInventory().items.stream()
                                            .filter(stack -> id.equals(Partners.id(stack)))
                                            .count()
                                    == 1,
                    "one retrieved original " + mode);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void partnerRestart(GameTestHelper h) throws Exception {
        var world = h.getLevel();
        var ledger = PartnerLedger.get(world);
        var dir = world.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        var probe = dir.resolve("bapp_forge_gametest_probe.dat");
        if (Files.exists(probe)) {
            var prior = NbtIo.readCompressed(probe, NbtAccounter.create(65536));
            var stack = ItemStack.parse(world.registryAccess(), prior).orElseThrow();
            h.assertTrue(ledger.matches(stack), "previous process UUID, owner and role");
            LogUtils.getLogger().info("BAPP Forge verified previous process identity");
        } else {
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var partner = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), true);
            NbtIo.writeCompressed((CompoundTag) partner.save(world.registryAccess()), probe);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void damagedPlacement(GameTestHelper h) {
        var world = h.getLevel();
        var registry = world.registryAccess();
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").get().getBlock());
        var at = h.absolutePos(pos);
        var doll = (PlushEntity) world.getBlockEntity(at);
        var invalid = new CompoundTag();
        var wrong = new ItemStack(Bapp.PLUSHIES.get("shiroko").get()).save(registry);
        invalid.put("stack", wrong.copy());
        doll.loadWithComponents(invalid, registry);
        h.assertTrue(
                !doll.validPlacement()
                        && doll.copy().isEmpty()
                        && wrong.equals(doll.saveWithoutMetadata(registry).get("stack")),
                "preserve invalid role");
        h.assertTrue(
                Block.getDrops(h.getBlockState(pos), world, at, doll).isEmpty(),
                "no standard fallback");
        var ledger = PartnerLedger.get(world);
        int before = ledger.save(new CompoundTag(), registry).getCompound("quarantine").size();
        h.setBlock(pos, Blocks.AIR);
        var after = ledger.save(new CompoundTag(), registry).getCompound("quarantine");
        h.assertTrue(
                after.size() == before + 1
                        && after.getAllKeys().stream()
                                .anyMatch(
                                        key ->
                                                after.getCompound(key).getLong("pos")
                                                        == at.asLong()),
                "quarantine on removal");
        h.succeed();
    }

    private static void reject(GameTestHelper h, Path dir, String reason) {
        boolean blocked = false;
        try {
            PartnerLedger.preflight(dir);
        } catch (IllegalStateException ex) {
            blocked = true;
        }
        h.assertTrue(blocked, reason);
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void ledgerSafety(GameTestHelper h) throws Exception {
        var dir = Files.createTempDirectory(Path.of("."), "ledger-test-");
        var target = dir.resolve(PartnerLedger.NAME + ".dat");
        var marker = dir.resolve(PartnerLedger.NAME + ".id");
        var registry = h.getLevel().registryAccess();
        var fixer = DataFixers.getDataFixer();
        var storage = new DimensionDataStorage(dir.toFile(), fixer, registry);
        var ledger = PartnerLedger.open(storage, dir);
        var id = UUID.randomUUID();
        var owner = UUID.randomUUID();
        ledger.register(id, owner, "hina");
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        CompanionIdentity.protect(stack);
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> {
                    tag.putUUID(CompanionIdentity.SERIAL, id);
                    tag.putUUID(CompanionIdentity.HOLDER, owner);
                });
        var position = h.absolutePos(new BlockPos(1, 1, 1));
        ledger.place(stack, h.getLevel(), position);
        storage.save();
        PartnerLedger.preflight(dir);
        var second = new DimensionDataStorage(dir.toFile(), fixer, registry);
        var restored = PartnerLedger.open(second, dir);
        h.assertTrue(
                restored.matches(stack) && restored.at(id, h.getLevel(), position),
                "anchor after disk reload");
        boolean duplicate = false;
        try {
            restored.register(id, UUID.randomUUID(), "hina");
        } catch (IllegalStateException expected) {
            duplicate = true;
        }
        h.assertTrue(duplicate && restored.matches(stack), "cannot overwrite owner");
        restored.remove(id, h.getLevel(), position.above());
        h.assertTrue(restored.placed(id), "wrong location cannot clear anchor");
        restored.remove(id, h.getLevel(), position);
        second.save();
        PartnerLedger.preflight(dir);
        var original = Files.readAllBytes(target);
        var root = NbtIo.readCompressed(target, NbtAccounter.create(1048576));
        h.assertTrue(
                root.getCompound("data").getCompound("anchors").isEmpty(), "persist retrieval");
        var future = root.copy();
        future.getCompound("data").putInt("storage_schema", 99);
        NbtIo.writeCompressed(future, target);
        reject(h, dir, "future schema");
        root.getCompound("data")
                .getCompound("identities")
                .getCompound(id.toString())
                .remove("owner");
        NbtIo.writeCompressed(root, target);
        reject(h, dir, "missing owner");
        Files.write(target, new byte[] {1, 2, 3});
        reject(h, dir, "truncated file");
        h.assertTrue(Files.size(target) == 3, "never replace invalid file");
        Files.write(target, original);
        Files.writeString(marker, UUID.randomUUID().toString());
        reject(h, dir, "wrong world");
        Files.delete(target);
        reject(h, dir, "missing ledger");
        boolean refused = false;
        try {
            PartnerLedger.fresh(target);
        } catch (IllegalStateException expected) {
            refused = true;
        }
        h.assertTrue(refused, "no empty fallback");
        Files.delete(marker);
        Files.delete(dir);
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void profileGrowth(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var partner = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        PartnerLife.second(p, partner, Bond.Mode.HELD, 12);
        PartnerLife.second(p, partner, Bond.Mode.HOTBAR, 12);
        var r = PartnerLife.profile(p, partner);
        h.assertTrue(
                r.getLong("time") == 1 && r.getDouble("meters") == 12 && r.getInt("bond") == 4,
                "single sample");
        PartnerLife.event(p, partner, "hug");
        int first = r.getInt("bond");
        PartnerLife.event(p, partner, "hug");
        h.assertTrue(
                r.getLong("hug") == 2 && r.getInt("bond") == first && first == 844, "hug cooldown");
        h.assertTrue(
                PartnerLife.profile(p, new ItemStack(Bapp.PLUSHIES.get("hina").get())) == null,
                "plain has no profile");
        var saved =
                PartnerLedger.get(h.getLevel())
                        .save(new CompoundTag(), h.getLevel().registryAccess());
        var loaded = new PartnerLedger(saved);
        h.assertTrue(
                loaded.identity(Partners.id(partner))
                        .getCompound("profiles")
                        .getCompound(p.getUUID().toString())
                        .equals(r),
                "profile persisted");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void upgrade(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var doll = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var inv = p.getInventory();
        inv.setItem(2, new ItemStack(Items.AMETHYST_SHARD));
        inv.setItem(3, new ItemStack(Items.STRING));
        h.assertTrue(
                !PartnerBuffs.install(p, doll, "speed") && inv.countItem(Items.AMETHYST_SHARD) == 1,
                "partial payment");
        inv.getItem(3).grow(1);
        h.assertTrue(
                PartnerBuffs.install(p, doll, "speed")
                        && inv.countItem(Items.STRING) == 0
                        && inv.countItem(Items.AMETHYST_SHARD) == 0
                        && PartnerBuffs.choices.size() == 14,
                "install");
        p.setItemSlot(EquipmentSlot.HEAD, doll);
        PartnerLife.profile(p, doll).putInt("bond", Bond.MAX);
        PartnerBuffs.apply(p);
        h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() == 2, "worn speed");
        h.assertTrue(PartnerBuffs.install(p, doll, "resistance"), "free switch");
        PartnerBuffs.apply(p);
        h.assertTrue(
                !p.hasEffect(MobEffects.MOVEMENT_SPEED)
                        && p.getEffect(MobEffects.DAMAGE_RESISTANCE).getAmplifier() == 1,
                "cap");
        PartnerBuffs.install(p, doll, "off");
        PartnerBuffs.apply(p);
        h.assertTrue(!p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "off");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void rescue(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var fuel = new ItemStack(Items.TOTEM_OF_UNDYING);
        var spare = fuel.copy();
        h.assertTrue(
                PartnerRescue.charge(p, stack, fuel)
                        && fuel.isEmpty()
                        && !PartnerRescue.charge(p, stack, spare)
                        && !spare.isEmpty(),
                "one charge");
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        p.setItemInHand(InteractionHand.OFF_HAND, spare);
        h.assertTrue(!PartnerRescue.rescue(p, p.damageSources().generic()), "vanilla totem first");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertTrue(!PartnerRescue.rescue(p, p.damageSources().fellOutOfWorld()), "void bypass");
        var deathEvent = new LivingDeathEvent(p, p.damageSources().generic());
        MinecraftForge.EVENT_BUS.post(deathEvent);
        boolean death = !deathEvent.isCanceled();
        h.assertTrue(
                !death
                        && p.getHealth() == 1
                        && !PartnerRescue.charged(stack)
                        && !PartnerRescue.rescue(p, p.damageSources().generic())
                        && p.hasEffect(MobEffects.FIRE_RESISTANCE)
                        && PartnerLife.profile(p, stack).getLong("rescue") == 1,
                "rescue once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void parcels(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var b =
                new ServerPlayer(
                        world.getServer(),
                        world,
                        new GameProfile(UUID.randomUUID(), "BappReceiver"),
                        ClientInformation.createDefault()) {
                    @Override
                    public void sendSystemMessage(Component c) {}
                };
        var ledger = PartnerLedger.get(world);
        var stack = Partners.enroll(a, new ItemStack(Bapp.PLUSHIES.get("hina").get()), true);
        var id = Partners.id(stack);
        PartnerRescue.charge(a, stack, new ItemStack(Items.TOTEM_OF_UNDYING));
        PartnerLife.profile(a, stack).putInt("bond", 12345);
        a.setItemInHand(InteractionHand.OFF_HAND, stack);
        var box = new ItemStack(Bapp.GIFT.get(), 3);
        a.getInventory().setItem(0, box);
        for (boolean recall : new boolean[] {true, false}) {
            h.assertTrue(
                    !PartnerMail.send(a, a, DyeColor.BLUE, "x")
                            && !PartnerMail.send(a, b, DyeColor.BLUE, "x".repeat(81)),
                    "bad address or message");
            h.assertTrue(
                    PartnerMail.send(a, b, DyeColor.BLUE, "ok")
                            && !ledger.matches(stack)
                            && !PartnerMail.claim(a, id)
                            && !PartnerMail.redirect(recall ? b : a, id, recall)
                            && PartnerMail.redirect(recall ? a : b, id, recall)
                            && PartnerMail.claim(a, id),
                    "redirect");
            var returned = a.getInventory().removeItemNoUpdate(1);
            h.assertTrue(!ledger.matches(stack) && ledger.matches(returned), "old receipt invalid");
            a.setItemInHand(InteractionHand.OFF_HAND, returned);
            stack = returned;
        }
        h.assertTrue(PartnerMail.send(a, b, DyeColor.RED, "test") && box.isEmpty(), "box cost");
        var copy = new PartnerLedger(ledger.save(new CompoundTag(), world.registryAccess()));
        h.assertTrue(
                !copy.matches(stack) && copy.parcels.contains(id.toString()), "persist escrow");
        h.assertTrue(
                !PartnerMail.claim(b, id)
                        && !ledger.parcels.getCompound(id.toString()).contains("ticket"),
                "no ticket without a connection");
        b.connection =
                new ServerGamePacketListenerImpl(
                        world.getServer(),
                        new Connection(PacketFlow.SERVERBOUND),
                        b,
                        CommonListenerCookie.createInitial(b.getGameProfile(), false));
        for (int i = 0; i < 36; i++) {
            b.getInventory().setItem(i, new ItemStack(Items.STONE));
        }
        h.assertTrue(!PartnerMail.claim(b, id), "full inventory");
        b.getInventory().removeItemNoUpdate(3);
        h.assertTrue(PartnerMail.claim(b, id) && !PartnerMail.claim(b, id), "single delivery");
        h.assertTrue(
                !ledger.ownedBy(a.getUUID()).contains(id)
                        && ledger.ownedBy(b.getUUID()).contains(id)
                        && ledger.sentBy(a.getUUID()).contains(id),
                "sender and recipient indexes");
        var received = b.getInventory().getItem(3);
        h.assertTrue(
                id.equals(Partners.id(received))
                        && PartnerRescue.charged(received)
                        && PartnerLife.owned(b, received)
                        && !PartnerLife.owned(a, stack)
                        && PartnerLife.profile(b, received).getInt("bond") != 12345
                        && ledger.history.getList(b.getUUID().toString(), 10).size() == 1,
                "transfer state");
        b.getInventory().removeItemNoUpdate(3);
        b.setItemInHand(InteractionHand.OFF_HAND, received);
        b.getInventory().setItem(0, new ItemStack(Bapp.GIFT.get()));
        h.assertTrue(
                PartnerMail.send(b, a, DyeColor.BLUE, "reunion") && PartnerMail.claim(a, id),
                "gift back");
        var profile = PartnerLife.profile(a, a.getInventory().getItem(0));
        h.assertTrue(
                profile.getInt("bond") >= 12345
                        && profile.getCompound("memories").contains("reunion"),
                "reunion");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void recovery(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var ledger = PartnerLedger.get(world);
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var id = Partners.id(stack);
        var drop = new ItemEntity(world, 0, 70, 0, stack);
        h.assertTrue(
                PartnerRecovery.protectedDrop(drop, p.damageSources().cactus()),
                "cactus protection");
        var tag = drop.saveWithoutId(new CompoundTag());
        tag.putShort("Age", (short) 5999);
        drop.load(tag);
        drop.tick();
        h.assertTrue(
                drop.isRemoved()
                        && !ledger.matches(stack)
                        && !PartnerRecovery.deliver(p)
                        && PartnerMail.claim(p, id),
                "expired original");
        var other = p.getInventory().removeItemNoUpdate(0);
        var falling = new ItemEntity(world, 0, world.getMinBuildHeight() - 70, 0, other);
        falling.tick();
        h.assertTrue(
                falling.isRemoved() && PartnerRecovery.deliver(p) && !PartnerRecovery.deliver(p),
                "void returns once");
        var returned = p.getInventory().getItem(0);
        PartnerRecovery.death(p);
        h.assertTrue(!returned.isEmpty() && ledger.matches(returned), "low bond");
        PartnerLife.profile(p, returned).putInt("bond", Bond.MAX);
        p.getInventory().setItem(1, returned.copy());
        PartnerRecovery.death(p);
        h.assertTrue(ledger.matches(returned), "duplicate must not enter death queue");
        p.getInventory().removeItemNoUpdate(1);
        PartnerRecovery.death(p);
        h.assertTrue(
                p.getInventory().getItem(0).isEmpty()
                        && PartnerRecovery.deliver(p)
                        && !ledger.matches(returned),
                "max bond death");
        var stale = new ItemEntity(world, 0, 70, 0, stack);
        int before =
                ledger.save(new CompoundTag(), world.registryAccess())
                        .getCompound("quarantine")
                        .size();
        h.assertTrue(
                PartnerRecovery.expiring(stale, false)
                        && !PartnerMail.claim(p, id)
                        && ledger.save(new CompoundTag(), world.registryAccess())
                                        .getCompound("quarantine")
                                        .size()
                                == before + 1,
                "quarantine stale receipt");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void restartEscrow(GameTestHelper h) throws Exception {
        var world = h.getLevel();
        var ledger = PartnerLedger.get(world);
        var probe =
                world.getServer()
                        .getWorldPath(LevelResource.ROOT)
                        .resolve("data/bapp_forge_mail_probe.dat");
        if (Files.exists(probe)) {
            var data = NbtIo.readCompressed(probe, NbtAccounter.create(65536));
            var id = data.getUUID("serial");
            var owner = ledger.identity(id).getUUID("owner");
            var m = ledger.parcels.getCompound(id.toString());
            var stack =
                    ItemStack.parse(world.registryAccess(), m.getCompound("stack")).orElseThrow();
            h.assertTrue(
                    ledger.automatic.get(owner).contains(id)
                            && ledger.authentic(stack)
                            && !ledger.matches(stack),
                    "persisted escrow");
            LogUtils.getLogger().info("BAPP Forge verified previous process escrow");
        } else {
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
            h.assertTrue(
                    PartnerMail.reserve(world, stack, new CompoundTag(), p.getUUID(), "auto"),
                    "queue");
            var data = new CompoundTag();
            data.putUUID("serial", Partners.id(stack));
            NbtIo.writeCompressed(data, probe);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void interruptedClaim(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var ledger = PartnerLedger.get(world);
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var id = Partners.id(stack);
        var m = new CompoundTag();
        h.assertTrue(PartnerMail.reserve(world, stack, m, p.getUUID(), "lost"), "escrow");
        var token = UUID.randomUUID();
        m.putUUID("ticket", token);
        var copy = new PartnerLedger(ledger.save(new CompoundTag(), world.registryAccess()));
        h.assertTrue(
                copy.automatic.get(p.getUUID()).contains(id)
                        && !PartnerMail.claim(p, id)
                        && p.getInventory().isEmpty(),
                "missing item must not be minted");
        p.getInventory().setItem(0, stack);
        h.assertTrue(!PartnerMail.claim(p, id), "unproven original held");
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> t.putUUID(CompanionIdentity.PREFIX + "receipt", token));
        h.assertTrue(
                PartnerMail.claim(p, id)
                        && ledger.matches(stack)
                        && !PartnerMail.claim(p, id)
                        && p.getInventory().getFreeSlot() == 1,
                "matching ticket consumed once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void mailFormat(GameTestHelper h) {
        var provider = h.getLevel().registryAccess();
        var data = new PartnerLedger().save(new CompoundTag(), provider);
        data.remove("parcels");
        try {
            new PartnerLedger(data);
            h.fail("partial v2");
        } catch (IllegalStateException expected) {
            h.assertTrue(expected.getMessage().contains("mail"), "missing mailbox");
        }
        var foreign = new PartnerLedger().save(new CompoundTag(), provider);
        foreign.putString("loader", "fabric");
        boolean refused = false;
        try {
            new PartnerLedger(foreign);
        } catch (IllegalStateException invalid) {
            refused = true;
        }
        h.assertTrue(refused, "wrong loader");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void partnerWorkSlot(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = station(h, player);
        player.containerMenu = menu;
        var inv = player.getInventory();
        player.setItemInHand(
                InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hina").get()));
        h.assertTrue(
                menu.registration() && menu.clickMenuButton(player, SewingMenu.ADOPT), "register");
        var id = Partners.id(player.getOffhandItem());
        h.assertTrue(
                menu.canLoadOffhand()
                        && !menu.quickMoveStack(player, SewingMenu.OFFHAND).isEmpty()
                        && player.getOffhandItem().isEmpty()
                        && id.equals(Partners.id(menu.doll())),
                "move into work slot");
        inv.setItem(0, new ItemStack(Items.STRING, 2));
        inv.setItem(1, new ItemStack(Items.AMETHYST_SHARD));
        inv.setItem(2, new ItemStack(Items.TOTEM_OF_UNDYING));
        inv.setItem(3, menu.doll().copy());
        h.assertTrue(
                !menu.clickMenuButton(player, SewingMenu.BUFF)
                        && !menu.clickMenuButton(player, SewingMenu.CHARGE)
                        && inv.countItem(Items.STRING) == 2,
                "refuse duplicate without spending");
        inv.removeItemNoUpdate(3);
        h.assertTrue(
                menu.clickMenuButton(player, SewingMenu.BUFF)
                        && menu.clickMenuButton(player, SewingMenu.CHARGE)
                        && !menu.clickMenuButton(player, SewingMenu.CHARGE)
                        && inv.countItem(Items.STRING) == 0
                        && inv.countItem(Items.AMETHYST_SHARD) == 0
                        && inv.countItem(Items.TOTEM_OF_UNDYING) == 0,
                "pay once");
        menu.removed(player);
        menu.removed(player);
        h.assertTrue(
                menu.doll().isEmpty()
                        && inv.items.stream()
                                        .filter(
                                                item ->
                                                        id.equals(Partners.id(item))
                                                                && PartnerRescue.charged(item))
                                        .count()
                                == 1,
                "close returns the original once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void corruptParcel(GameTestHelper h) {
        var world = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = Partners.enroll(player, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var copy =
                new PartnerLedger(
                        PartnerLedger.get(world).save(new CompoundTag(), world.registryAccess()));
        var row = new CompoundTag();
        row.putUUID("from", player.getUUID());
        row.putUUID("to", player.getUUID());
        row.putString("kind", "lost");
        row.put("stack", stack.save(world.registryAccess()));
        copy.parcels.put(Partners.id(stack).toString(), row);
        copy.verifyParcels(world);
        row.put("stack", new ItemStack(Items.STONE).save(world.registryAccess()));
        boolean blocked = false;
        try {
            copy.verifyParcels(world);
        } catch (IllegalStateException expected) {
            blocked = true;
        }
        h.assertTrue(
                blocked && copy.parcels.contains(Partners.id(stack).toString()),
                "preserve mismatched escrow");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void destroyedPartner(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var stack = Partners.enroll(player, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var id = Partners.id(stack);
        var drop = new ItemEntity(world, 0, 70, 0, stack);
        drop.hurt(player.damageSources().cactus(), 10);
        var ledger = PartnerLedger.get(world);
        var parcel = ledger.parcels.getCompound(id.toString());
        h.assertTrue(
                drop.isRemoved()
                        && "auto".equals(parcel.getString("kind"))
                        && !parcel.getBoolean("void")
                        && !ledger.matches(stack),
                "destroyed partner reserved, not a void fall");
        h.assertTrue(
                PartnerRecovery.deliver(player)
                        && !PartnerRecovery.deliver(player)
                        && id.equals(Partners.id(player.getInventory().getItem(0))),
                "single return");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletSession(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var id = Bapp.id("schale_tablet");
        var grid =
                CraftingInput.of(
                        2,
                        1,
                        List.of(new ItemStack(Bapp.PATTERN.get()), new ItemStack(Items.BOOK)));
        var recipe =
                world.getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, grid, world)
                        .orElseThrow();
        var tablet = recipe.value().assemble(grid, world.registryAccess());
        h.assertTrue(
                id.equals(recipe.id())
                        && id.equals(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                                        Bapp.TABLET.get()))
                        && tablet.is(Bapp.TABLET.get())
                        && tablet.getCount() == 1
                        && tablet.getMaxStackSize() == 1,
                "tablet registry and crafting");
        p.setItemInHand(InteractionHand.MAIN_HAND, tablet);
        var home = TabletNetwork.start(p);
        var request =
                new TabletNetwork.Request(
                        home.token(), TabletNetwork.Op.HOME, TabletNetwork.NONE, 0, "", "", 0);
        var buf =
                new RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), world.registryAccess());
        try {
            TabletNetwork.Request.CODEC.encode(buf, request);
            var decoded = TabletNetwork.Request.CODEC.decode(buf);
            h.assertTrue(request.equals(decoded), "request codec");
            var reply = TabletNetwork.handle(p, decoded);
            h.assertTrue(reply != null && TabletNetwork.handle(p, decoded) == null, "replay");
            TabletNetwork.View.CODEC.encode(buf, reply);
            h.assertTrue(reply.equals(TabletNetwork.View.CODEC.decode(buf)), "reply codec");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(
                    TabletNetwork.handle(
                                    p,
                                    new TabletNetwork.Request(
                                            reply.token(),
                                            TabletNetwork.Op.HOME,
                                            TabletNetwork.NONE,
                                            0,
                                            "",
                                            "",
                                            0))
                            == null,
                    "tablet required");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void studentDirectory(GameTestHelper h) throws Exception {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hina").get()));
        var home = TabletNetwork.start(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertTrue(
                home.data().getCompound("owned").contains("hina")
                        && !Patterns.known(p, "hina")
                        && Patterns.collected(p, "hina"),
                "collection separate from pattern");
        h.assertTrue(
                VariantUnlocks.student("hoshino-wandering").equals("hoshino"),
                "variant inheritance");
        for (var id : RoleLifecycle.designs()) {
            var base = VariantUnlocks.student(id);
            try (var in =
                    Bapp.class.getResourceAsStream(
                            "/assets/" + Bapp.ID + "/profiles/" + base + ".json")) {
                h.assertTrue(
                        in != null
                                && !StudentCatalog.profile(
                                                StudentCatalog.read(in),
                                                StudentCatalog.Profile.EMPTY)
                                        .fields()
                                        .isEmpty(),
                        "base profile " + base);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletSharedUi(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var id = Partners.id(stack);
        var home = TabletNetwork.start(p);
        h.assertTrue(
                home.data().getInt("homeTotal") == 1
                        && home.data().getString("featured").equals("hina"),
                "home");
        var roster = new TabletRoster(() -> List.of("hina"));
        h.assertTrue(roster.academy("hina").equals(roster.academy("beena")), "inherited school");
        com.mojang.logging.LogUtils.getLogger()
                .info("BAPP_ACADEMY hina {}", roster.academy("hina"));
        roster.refine(roster.academy("hina"), key -> true, Set.of("hina"));
        roster.filter(TabletRoster.Filter.FAVORITES);
        h.assertTrue(
                roster.filteredSize() == 1 && "hina".equals(roster.selected()), "school favorites");
        var star = new TabletNetwork.Request(home.token(), TabletNetwork.Op.STAR, id, 0, "", "", 0);
        var starred = TabletNetwork.handle(p, star);
        h.assertTrue(
                starred.data().getString("action").equals("starred")
                        && TabletNetwork.handle(p, star) == null,
                "star once");
        var rows = new CompoundTag();
        TabletPages.partners(p, 0, rows);
        var row = rows.getList("rows", 10).getCompound(0);
        h.assertTrue(
                row.getBoolean("starred")
                        && row.getBoolean("managed")
                        && row.getBoolean("carried")
                        && row.getString("fullSerial").equals(id.toString())
                        && rows.getInt("partners") == 1,
                "shared partner row");
        var denied =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                starred.token(), TabletNetwork.Op.RETIRE, id, 0, "", "", 0));
        h.assertTrue(
                denied.data().getString("action").equals("failed") && Partners.numbered(stack),
                "challenge required");
        var prepare =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                denied.token(), TabletNetwork.Op.PREPARE, id, 0, "", "", 0));
        var ticket = prepare.data().getString("challenge");
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        var changed =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                prepare.token(), TabletNetwork.Op.RETIRE, id, 0, ticket, "", 0));
        h.assertTrue(
                !ticket.isBlank() && changed.data().getString("action").equals("failed"),
                "changed offhand");
        var retry =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                changed.token(), TabletNetwork.Op.PREPARE, id, 0, "", "", 0));
        var confirm =
                new TabletNetwork.Request(
                        retry.token(),
                        TabletNetwork.Op.RETIRE,
                        id,
                        0,
                        retry.data().getString("challenge"),
                        "",
                        0);
        h.assertTrue(
                TabletNetwork.handle(p, confirm).data().getString("action").equals("released")
                        && TabletNetwork.handle(p, confirm) == null
                        && Partners.standard(p.getOffhandItem()),
                "confirmed once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletPartners(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        p.setItemInHand(
                InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hina").get(), 2));
        var home = TabletNetwork.start(p);
        var bad =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                home.token(),
                                TabletNetwork.Op.ADOPT,
                                TabletNetwork.NONE,
                                0,
                                "hoshino",
                                "",
                                0));
        h.assertTrue(
                !bad.data().contains("partner") && p.getOffhandItem().getCount() == 2,
                "stale offhand");
        var view =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                bad.token(),
                                TabletNetwork.Op.ADOPT,
                                TabletNetwork.NONE,
                                0,
                                "hina",
                                "",
                                0));
        var id = Partners.id(p.getOffhandItem());
        var rows = view.data().getList("rows", 10);
        h.assertTrue(
                view.data().getUUID("partner").equals(id)
                        && rows.size() == 1
                        && rows.getCompound(0).getUUID("id").equals(id)
                        && !rows.getCompound(0).contains("profiles")
                        && p.getInventory().getItem(0).getCount() == 1,
                "register and list");
        for (int i = 0; i < 32; i++) {
            Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        }
        var first = new net.minecraft.nbt.CompoundTag();
        var next = new net.minecraft.nbt.CompoundTag();
        TabletPages.partners(p, 0, first);
        TabletPages.partners(p, 1, next);
        h.assertTrue(
                first.getBoolean("more")
                        && first.getList("rows", 10).size() == 32
                        && next.getList("rows", 10).size() == 1
                        && !next.getBoolean("more"),
                "bounded pages");
        h.assertTrue(Partners.manage(p, id, false), "erase from paginated roster");
        var reduced = new CompoundTag();
        TabletPages.partners(p, 1, reduced);
        h.assertTrue(
                reduced.getInt("page") == 0
                        && reduced.getInt("partners") == 32
                        && !reduced.getBoolean("more")
                        && reduced.getList("rows", 10).size() == 32,
                "erase before pagination");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletMail(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var id = Partners.id(stack);
        var world = h.getLevel();
        var mail = new net.minecraft.nbt.CompoundTag();
        mail.putString("color", "red");
        mail.putString("note", "<click>literal");
        var to = UUID.randomUUID();
        h.assertTrue(PartnerMail.reserve(world, stack, mail, to, "gift"), "reserve");
        var first = TabletNetwork.start(p);
        var out =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                first.token(), TabletNetwork.Op.MAIL, id, 0, "", "", 0));
        var row = out.data().getList("rows", 10).getCompound(0);
        h.assertTrue(
                !row.getBoolean("incoming")
                        && !row.contains("stack")
                        && !row.contains("ticket")
                        && row.getString("note").equals("<click>literal"),
                "outbox projection");
        var wrong =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                out.token(), TabletNetwork.Op.CLAIM, id, 0, "", "", 0));
        h.assertTrue(wrong.data().getString("result").equals("failed"), "sender cannot claim");
        var back =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                wrong.token(), TabletNetwork.Op.RECALL, id, 0, "", "", 0));
        var claim =
                new TabletNetwork.Request(back.token(), TabletNetwork.Op.CLAIM, id, 0, "", "", 0);
        h.assertTrue(
                TabletNetwork.handle(p, claim).data().getList("rows", 10).isEmpty()
                        && TabletNetwork.handle(p, claim) == null
                        && id.equals(Partners.id(p.getInventory().getItem(1))),
                "claim once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletResources(GameTestHelper h) throws Exception {
        for (String key :
                List.of("roster", "partners", "office", "compose", "preferences", "goals")) {
            try (var icon =
                    Bapp.class.getResourceAsStream(
                            "/assets/" + Bapp.ID + "/textures/gui/apps/" + key + ".png")) {
                h.assertTrue(icon != null && icon.read() == 137, "app " + key);
            }
        }
        var plushTag = TagKey.create(Registries.ITEM, Bapp.id("plushies"));
        for (var entry : Bapp.PLUSHIES.entrySet()) {
            h.assertTrue(
                    new ItemStack(entry.getValue().get()).is(plushTag),
                    "missing plush tag " + entry.getKey());
        }
        h.assertTrue(!new ItemStack(Bapp.TABLET.get()).is(plushTag), "tablet is not a plush");
        var goals = h.getLevel().getServer().getAdvancements();
        for (String name :
                List.of(
                        "schale_tablet",
                        "met",
                        "charge",
                        "reunion",
                        "returned",
                        "gift",
                        "void",
                        "set34",
                        "nap",
                        "dragon",
                        "wolf",
                        "snow",
                        "trade")) {
            h.assertTrue(goals.get(Bapp.id("companions/" + name)) != null, "missing goal " + name);
        }

        for (String name :
                List.of("sewing_station", "blank_pattern", "gift_box", "schale_tablet")) {
            h.assertTrue(
                    goals.get(Bapp.id("recipes/misc/" + name)) != null,
                    "missing recipe advancement " + name);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletIsolation(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var other =
                new Player(
                        world,
                        BlockPos.ZERO,
                        0,
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "BappViewer")) {
                    public boolean isCreative() {
                        return false;
                    }

                    public boolean isSpectator() {
                        return false;
                    }
                };
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        var partner = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        var id = Partners.id(partner);
        var m = new net.minecraft.nbt.CompoundTag();
        h.assertTrue(PartnerMail.reserve(world, partner, m, p.getUUID(), "lost"), "owner escrow");
        var first = TabletNetwork.start(p);
        var second = TabletNetwork.start(other);
        var stolen =
                new TabletNetwork.Request(first.token(), TabletNetwork.Op.CLAIM, id, 0, "", "", 0);
        h.assertTrue(TabletNetwork.handle(other, stolen) == null, "session bound to actor");
        var reply =
                TabletNetwork.handle(
                        other,
                        new TabletNetwork.Request(
                                second.token(), TabletNetwork.Op.CLAIM, id, 0, "", "", 0));
        h.assertTrue(
                reply.data().getList("rows", 10).isEmpty()
                        && "failed".equals(reply.data().getString("result")),
                "no mailbox leakage");
        var profiles =
                TabletNetwork.handle(
                        other,
                        new TabletNetwork.Request(
                                reply.token(), TabletNetwork.Op.PARTNERS, id, 0, "", "", 0));
        h.assertTrue(
                profiles.data().getList("rows", 10).isEmpty() && other.getOffhandItem().isEmpty(),
                "private profile");
        h.assertTrue(
                TabletNetwork.handle(p, stolen).data().getString("result").equals("done"),
                "owner retains claim");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletPrices(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        var view = TabletNetwork.start(p);
        var bytes = view.data().getByteArray("prices");
        var buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        try {
            var prices = SewingMenu.readPrices(buf, p.registryAccess());
            for (var role : RoleLifecycle.designs()) {
                h.assertTrue(
                        prices.forId(role) != null && Bapp.COLORS.containsKey(role),
                        "tablet data " + role);
            }
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletErase(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET.get()));
        var stack = Partners.enroll(p, TabletAccess.preview("hina"), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var id = Partners.id(stack);
        var home = TabletNetwork.start(p);
        var request =
                new TabletNetwork.Request(home.token(), TabletNetwork.Op.ERASE, id, 0, "", "", 0);
        var reply = TabletNetwork.handle(p, request);
        h.assertTrue(
                reply.data().getList("rows", 10).isEmpty()
                        && reply.data().getInt("homeTotal") == 0
                        && TabletNetwork.handle(p, request) == null
                        && PartnerLedger.get(h.getLevel()).matches(stack)
                        && id.equals(Partners.id(p.getOffhandItem())),
                "erase only hides profile");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void tabletLocation(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = Partners.enroll(p, TabletAccess.preview("hina"), false);
        var id = Partners.id(stack);
        var ledger = PartnerLedger.get(h.getLevel());
        var scan = new PartnerLocator.Scan(ledger, id, 64);
        var box =
                new net.minecraft.world.level.block.entity.ChestBlockEntity(
                        BlockPos.ZERO,
                        net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        box.setItem(0, stack);
        box.lockKey = new net.minecraft.world.LockCode("locked");
        h.assertTrue(!scan.block(box), "locked chest");
        box.lockKey = net.minecraft.world.LockCode.NO_LOCK;
        h.assertTrue(scan.block(box) && box.getItem(0) == stack, "read only");
        h.assertTrue(!new PartnerLocator.Scan(ledger, id, 0).block(box), "budget");
        var marker =
                new TabletMarker(
                        h.getLevel().dimension().location(),
                        id,
                        List.of(new TabletMarker.Target(BlockPos.ZERO, -1)));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            TabletMarker.CODEC.encode(buf, marker);
            h.assertTrue(
                    marker.equals(TabletMarker.CODEC.decode(buf)) && !buf.isReadable(), "marker");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void particleResources(GameTestHelper h) throws Exception {
        for (var name : List.of("note", "star")) {
            var type = name.equals("star") ? Bapp.STAR.get() : Bapp.NOTE.get();
            h.assertTrue(
                    Bapp.id(name)
                            .equals(
                                    net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE
                                            .getKey(type)),
                    name);
            try (var json =
                            Bapp.class.getResourceAsStream(
                                    "/assets/" + Bapp.ID + "/particles/" + name + ".json");
                    var png =
                            Bapp.class.getResourceAsStream(
                                    "/assets/" + Bapp.ID + "/textures/particle/" + name + ".png")) {
                h.assertTrue(
                        json != null
                                && JsonParser.parseString(
                                                new String(
                                                        json.readAllBytes(),
                                                        StandardCharsets.UTF_8))
                                        .getAsJsonObject()
                                        .getAsJsonArray("textures")
                                        .get(0)
                                        .getAsString()
                                        .equals(Bapp.id(name).toString())
                                && png != null
                                && png.read() == 137,
                        "sprite " + name);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void actionWheel(GameTestHelper h) {
        var world = h.getLevel();
        var player =
                new ServerPlayer(
                        world.getServer(),
                        world,
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Wheel"),
                        ClientInformation.createDefault());
        player.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER.get()));
        var stack = new ItemStack(Bapp.PLUSHIES.get("rio").get());
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        var offer = ActionWheel.offer(player, null);
        player.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
        h.assertTrue(!ActionWheel.choose(player, offer.token(), "sakurono_rio"), "swapped stack");
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        var next = ActionWheel.offer(player, null);
        h.assertTrue(
                ActionWheel.choose(player, next.token(), "sakurono_rio")
                        && !ActionWheel.choose(player, next.token(), "default")
                        && Partners.standard(stack),
                "single-use token");
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos, Bapp.PLUSHIES.get("rio").get().getBlock());
        var doll = (PlushEntity) world.getBlockEntity(h.absolutePos(pos));
        doll.store(stack);
        h.assertTrue(
                doll.action().equals("sakurono_rio")
                        && doll.actionStart == Long.MIN_VALUE
                        && !doll.selectAction("sakurono_haruka", 12)
                        && doll.selectAction("sakurono_rio", 13),
                "role and replay");
        var view = doll.getUpdateTag(world.registryAccess());
        h.assertTrue(view.getLong("actionStart") == 13 && !view.contains("stack"), "viewer sync");
        var saved = doll.saveWithoutMetadata(world.registryAccess());
        doll.loadWithComponents(saved, world.registryAccess());
        h.assertTrue(
                doll.actionStart == Long.MIN_VALUE
                        && doll.action().equals("sakurono_rio")
                        && !saved.contains("actionStart"),
                "persist selection only");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void layersAndEquipment(GameTestHelper h) throws Exception {
        var wearer = h.makeMockPlayer(GameType.SURVIVAL);
        for (String id : RoleLifecycle.designs()) {
            var stack = new ItemStack(Bapp.PLUSHIES.get(id).get());
            h.assertTrue(wearer.getEquipmentSlotForItem(stack) == EquipmentSlot.HEAD, "head " + id);
            try (var in =
                    Bapp.class.getResourceAsStream(
                            "/assets/" + Bapp.ID + "/models/item/" + id + ".json")) {
                var model =
                        JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                                .getAsJsonObject();
                h.assertTrue(
                        "minecraft:builtin/entity".equals(model.get("parent").getAsString())
                                && model.getAsJsonObject("display").has("head"),
                        "head transform " + id);
            }
        }
        h.assertTrue(
                Bapp.class.getResource(
                                "/assets/"
                                        + Bapp.ID
                                        + "/models/block/layers/koyuki-ice/translucent.json")
                        != null,
                "ice overlay");
        var policy = FeedbackPolicy.Density.STANDARD;
        h.assertTrue(
                policy.allowance(6, 0, 0, 4) == 0
                        && policy.allowance(6, 1, 4, 4) == 0
                        && policy.allowance(6, 1, 0, 4) == 1,
                "particle cap");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void poseParity(GameTestHelper h) {
        var samples = new dev.bapp.core.Dance.Samples();
        for (int frame = 0; frame < 120; frame++) {
            for (int i = 0; i < 128; i++) {
                var d = new dev.bapp.core.Dance(i % 8, 10, frame < 64 ? -1 : 64);
                float partial = (frame % 3) / 3f;
                h.assertTrue(
                        samples.get(d, frame, partial).equals(d.sample(frame, partial)),
                        "shared clock differs");
            }
        }
        var slides = new MotionClip.Samples();
        for (var entry : Motions.catalogue().entries().values()) {
            var track = entry.action().clip().root();
            for (int i = 0; i < 100; i++) {
                double t = i / 10.;
                h.assertTrue(
                        slides.get(track, t).equals(track.sample(t))
                                && slides.get(track, t) == slides.get(track, t),
                        "motion cache mismatch");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void pinRoundTrip(GameTestHelper h) {
        var world = h.getLevel();
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").get().getBlock());
        var doll = (PlushEntity) world.getBlockEntity(h.absolutePos(pos));
        doll.store(TabletAccess.preview("hina"));
        doll.clock = new Dance(0, 12, -1);
        h.assertTrue(doll.togglePin(31) && Bapp.pinned(doll), "pin during dance");
        float yaw = doll.yaw(0);
        var view = doll.getUpdateTag(world.registryAccess());
        h.assertTrue(
                view.getFloat("pin") == yaw && !view.contains("stack") && view.getInt("beat") == 12,
                "public pose");
        var saved = doll.saveWithoutMetadata(world.registryAccess());
        var copy = new PlushEntity(doll.getBlockPos(), doll.getBlockState());
        copy.loadWithComponents(saved, world.registryAccess());
        h.assertTrue(
                copy.pinned()
                        && copy.standard()
                        && PosePin.pinned(copy.copy())
                        && copy.yaw(180) == yaw,
                "persistent pin");
        h.assertTrue(!doll.togglePin(38) && !PosePin.pinned(doll.copy()), "clear pin");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void actionTools(GameTestHelper h) {
        var world = h.getLevel();
        for (var name : List.of("pose_pin", "action_controller")) {
            var key = Bapp.id(name);
            h.assertTrue(
                    world.getRecipeManager().byKey(key).isPresent()
                            && world.getServer()
                                            .getAdvancements()
                                            .get(Bapp.id("recipes/misc/" + name))
                                    != null,
                    "tool " + name);
        }
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var offer = new ActionWheel(UUID.randomUUID(), "rio", "default", true);
            ActionWheel.CODEC.encode(buf, offer);
            h.assertTrue(offer.equals(ActionWheel.CODEC.decode(buf)) && !buf.isReadable(), "offer");
            var selection = new ActionWheel.Choice(offer.token(), "sakurono_rio");
            ActionWheel.Choice.CODEC.encode(buf, selection);
            h.assertTrue(
                    selection.equals(ActionWheel.Choice.CODEC.decode(buf)) && !buf.isReadable(),
                    "choice");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void voiceCue(GameTestHelper h) {
        var b =
                new RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            for (String action : StudentCatalog.ACTIONS) {
                var packet = new VoiceCue("hina", action);
                VoiceCue.CODEC.encode(b, packet);
                h.assertTrue(
                        b.readableBytes() < 32 && packet.equals(VoiceCue.CODEC.decode(b)),
                        "bounded cue");
            }
        } finally {
            b.release();
        }
        var policy = new FeedbackPolicy();
        var empty = new FeedbackPolicy.Candidate("chat", false, 0, 0, List.of());
        h.assertTrue(policy.choose(0, false, List.of(empty)).isEmpty(), "silent pack");
        policy.started(1, false);
        h.assertTrue(
                !policy.allow(2, false, false) && policy.allow(2, true, true), "rescue priority");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void captions(GameTestHelper h) {
        var data =
                JsonParser.parseString(
                                """
            {"version":1,"entries":[{"id":"a","category":"chat","sound":"voice/hina/a",
             "captions":{"en_us":"test","zh_cn":"test","ja_jp":"test","ko_kr":"test"}}]}
            """)
                        .getAsJsonObject();
        var lines = StudentCatalog.library(data, List.of());
        var inherit =
                JsonParser.parseString("{\"version\":1,\"mode\":\"extend\"}").getAsJsonObject();
        h.assertTrue(
                StudentCatalog.library(inherit, lines).getFirst().captions().size() == 4
                        && VariantUnlocks.student("beena").equals("hina"),
                "four captions and inheritance");
        h.assertTrue(
                StudentCatalog.legacy(key -> List.of("voice/hina/a"))
                        .getFirst()
                        .captions()
                        .isEmpty(),
                "do not invent captions for legacy sound events");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void voiceLibrary(GameTestHelper h) {
        var lines = StudentCatalog.legacy(k -> List.of("voice/shared", "voice/" + k));
        h.assertTrue(
                lines.size() == StudentCatalog.ACTIONS.size() + 1, "legacy event deduplication");
        var clear = JsonParser.parseString("{\"version\":1,\"entries\":[]}").getAsJsonObject();
        h.assertTrue(
                StudentCatalog.library(clear, lines).isEmpty()
                        && StudentCatalog.library(null, lines).equals(lines),
                "explicit empty versus missing library");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void snapshot(GameTestHelper h) throws ReflectiveOperationException {
        verifyOptionalSource(h);
        var sources = new MusicSources();
        Object moving = new Object(), other = new Object();
        h.assertTrue(sources.refresh(32), "first poll");
        sources.playing(moving, -.5, 0, .5, 100);
        var first = sources.at(15.5, 0, .5);
        h.assertTrue(
                first.beat() == 12 && first.start() == 32 && first.equals(sources.at(-16.5, 0, .5)),
                "shared clock");
        h.assertTrue(
                sources.at(15.5, 1, .5) == Dance.IDLE && !sources.refresh(38), "range and cache");
        h.assertTrue(sources.refresh(40), "next poll");
        sources.playing(moving, 17, 0, .5, 16);
        sources.playing(other, 18, 0, .5, 2);
        h.assertTrue(
                sources.at(0, 0, .5) == Dance.IDLE && sources.at(17, 0, .5).equals(first),
                "motion");
        h.assertTrue(
                sources.at(18, 0, .5).start() == 40 && sources.at(17.5, 0, .5).equals(first),
                "nearest and tie");
        sources.refresh(48);
        sources.playing(other, 18, 0, .5, 2);
        h.assertTrue(sources.at(21, 0, .5) == Dance.IDLE, "speaker range");
        sources.refresh(56);
        sources.playing(moving, 17, 0, .5, 16);
        h.assertTrue(sources.at(17, 0, .5).start() == 56, "restart");
        sources.refresh(64);
        h.assertTrue(sources.at(17, 0, .5) == Dance.IDLE, "stop");
        h.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void serviceRecipes(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var services = StationService.buffs();
        var charge = StationService.CHARGE;
        h.assertTrue(
                services.size() == PartnerBuffs.choices.size()
                        && !services.isEmpty()
                        && services.stream().map(StationService::path).distinct().count()
                                == services.size(),
                "one recipe per effect");
        h.assertTrue(
                charge.error(p, p.getOffhandItem()) != null
                        && charge.materials().size() == 1
                        && charge.materials().getFirst().is(Items.TOTEM_OF_UNDYING),
                "charge needs partner and totem");
        var stack = Partners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina").get()), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var original = stack.copy();
        for (var service : services) {
            var needs = service.materials();
            h.assertTrue(
                    needs.size() == 2
                            && needs.getFirst().is(Items.AMETHYST_SHARD)
                            && needs.getFirst().getCount() == 1
                            && needs.getLast().is(Items.STRING)
                            && needs.getLast().getCount() == 2,
                    "upgrade amounts");
            h.assertTrue(
                    service.error(p, p.getOffhandItem()) == null
                            && service.outputs().size() == RoleLifecycle.designs().size()
                            && service.outputs().stream().noneMatch(Partners::numbered),
                    "preview without identity");
        }
        h.assertTrue(
                charge.error(p, p.getOffhandItem()) == null && ItemStack.matches(original, stack),
                "read only preview");
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        other.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
        h.assertTrue(charge.error(other, other.getOffhandItem()) != null, "wrong holder");
        p.getInventory().setItem(1, new ItemStack(Items.AMETHYST_SHARD));
        p.getInventory().setItem(2, new ItemStack(Items.STRING, 2));
        var first = services.getFirst();
        h.assertTrue(
                PartnerBuffs.install(p, stack, first.effect())
                        && "viewer.active".equals(first.error(p, p.getOffhandItem()))
                        && PartnerRescue.charge(p, stack, new ItemStack(Items.TOTEM_OF_UNDYING))
                        && "viewer.charged".equals(charge.error(p, p.getOffhandItem()))
                        && first.effect().equals(PartnerBuffs.choice(stack)),
                "no double spend");
        System.out.println(
                "BAPP service previews: upgrades="
                        + services.size()
                        + " charge=1 designs="
                        + charge.inputs().size());
        h.succeed();
    }

    // Keep the fake source confined to this synchronous server tick.
    @SuppressWarnings("unchecked")
    private static void verifyOptionalSource(GameTestHelper h) throws ReflectiveOperationException {
        var field = ExternalMusic.class.getDeclaredField("providers");
        field.setAccessible(true);
        var providers = (List<ExternalMusic.Provider>) field.get(null);
        if (!providers.isEmpty()) return;
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1)).above(64);
        int[] calls = {0};
        ExternalMusic.Provider source =
                (level, at, sources, checked, refresh) -> {
                    calls[0]++;
                    sources.playing(calls, at.getX() + .5, at.getY() + .5, at.getZ() + .5, 16);
                };
        providers.add(source);
        try {
            var beat = Music.at(world, pos);
            h.assertTrue(
                    beat.beat() > 0 && beat.equals(Music.at(world, pos)) && calls[0] == 1,
                    "external source and chunk cache");
        } finally {
            providers.remove(source);
        }
        h.assertTrue(Music.at(world, pos) == Dance.IDLE, "fallback without integration");
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void optionalViewer(GameTestHelper h) {
        boolean installed = net.minecraftforge.fml.ModList.get().isLoaded("jei");
        h.assertTrue(installed == Boolean.getBoolean("bapp.expectJei"), "JEI fixture mismatch");
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = station(h, p);
        String role = RoleLifecycle.designs().getFirst();
        var price = menu.prices.forId(role);
        h.assertTrue(menu.transferIndex(role, price) < 0, "unknown pattern");
        Patterns.learn(p, role);
        menu.broadcastChanges();
        h.assertTrue(
                menu.transferIndex(role, price) == 0 && menu.transferIndex(role, null) < 0,
                "known pattern and stale price");
        LogUtils.getLogger().info("BAPP Forge JEI fixture loaded={}", installed);
        h.succeed();
    }
}
