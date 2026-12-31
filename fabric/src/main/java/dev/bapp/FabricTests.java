package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.MusicSources;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

public final class FabricTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void sewing(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        var world = h.getLevel();
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION);
        p.setPos(h.absolutePos(pos).getCenter());
        var inv = p.getInventory();
        var menu = new SewingMenu(1, inv, ContainerLevelAccess.create(world, h.absolutePos(pos)));
        h.assertTrue(
                menu.slots.size() == 38
                        && menu.getSlot(0).x == SewingGrid.WORK_X
                        && menu.getSlot(0).y == SewingGrid.WORK_Y
                        && menu.getSlot(37).getContainerSlot() == 40,
                "shared sewing layout keeps work and offhand indices");
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.getSlot(i);
            h.assertTrue(
                    slot.x >= 0 && slot.x + 16 <= 274 && slot.y >= 0 && slot.y + 16 <= 222,
                    "slot bounds");
            for (int j = 0; j < i; j++) {
                var other = menu.getSlot(j);
                h.assertTrue(
                        Math.abs(slot.x - other.x) >= 18 || Math.abs(slot.y - other.y) >= 18,
                        "overlapping slots");
            }
        }
        int learn = 2 * RoleLifecycle.designs().indexOf("hina");
        inv.setItem(0, new ItemStack(Bapp.PATTERN, 2));
        h.assertTrue(
                !menu.clickMenuButton(p, -1)
                        && !menu.clickMenuButton(p, 2 * RoleLifecycle.designs().size()),
                "invalid index");
        h.assertTrue(!menu.clickMenuButton(p, learn + 1), "locked");
        h.assertTrue(
                menu.clickMenuButton(p, learn) && !menu.clickMenuButton(p, learn), "learn once");
        h.assertTrue(inv.getItem(0).getCount() == 1, "one pattern");
        inv.setItem(1, new ItemStack(Blocks.WHITE_WOOL, 2));
        inv.setItem(2, new ItemStack(Items.STRING, 3));
        h.assertTrue(
                !menu.clickMenuButton(p, learn + 1)
                        && inv.getItem(1).getCount() == 2
                        && inv.getItem(2).getCount() == 3,
                "no partial payment");
        inv.getItem(2).grow(1);
        h.assertTrue(menu.clickMenuButton(p, learn + 1), "sew");
        h.assertTrue(
                inv.countItem(Bapp.PLUSHIES.get("hina")) == 1
                        && inv.countItem(Items.STRING) == 0
                        && inv.countItem(Blocks.WHITE_WOOL.asItem()) == 0,
                "payment and output");
        h.setBlock(pos, Blocks.AIR);
        h.assertTrue(!menu.clickMenuButton(p, 0), "closed station");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void catalogue(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter().add(0, .5, 0), Direction.UP, base, false);
        var world = h.getLevel();
        h.assertTrue(
                RoleLifecycle.designs()
                        .equals(
                                Bapp.PLUSHIES.keySet().stream()
                                        .filter(RoleLifecycle::active)
                                        .toList()),
                "catalogue");
        for (String role : RoleLifecycle.designs()) {
            var item = Bapp.PLUSHIES.get(role);
            h.assertTrue(BuiltInRegistries.ITEM.get(Bapp.id(role)) == item, "item " + role);
            var stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("test"));
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
            h.assertTrue(
                    h.getBlockState(pos).is(item.getBlock()) && stack.isEmpty(), "place " + role);
            var doll = (PlushEntity) world.getBlockEntity(h.absolutePos(pos));
            var saved = doll.saveWithoutMetadata(world.registryAccess());
            var copy = new PlushEntity(h.absolutePos(pos), h.getBlockState(pos));
            copy.loadWithComponents(saved, world.registryAccess());
            h.assertTrue(copy.copy().getHoverName().getString().equals("test"), "NBT " + role);
            p.setShiftKeyDown(true);
            h.useBlock(pos, p);
            h.assertTrue(
                    h.getBlockState(pos).isAir() && p.getInventory().countItem(item) == 1,
                    "retrieve " + role);
            p.getInventory().clearContent();
            p.setShiftKeyDown(false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void press(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.PLUSHIES.get("mutsuki").getBlock());
        h.useBlock(pos, p);
        h.assertTrue(!Patterns.known(p, "mutsuki-ii"), "requires rocket");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FIREWORK_ROCKET));
        h.useBlock(pos, p);
        h.assertTrue(Patterns.known(p, "mutsuki-ii"), "offhand discovery");
        h.runAfterDelay(
                5,
                () -> {
                    var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
                    h.assertTrue(
                            doll.press.squash(h.getLevel().getGameTime(), 0).height() < 1, "press");
                    h.succeed();
                });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stationRecipes(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        for (String name : java.util.List.of("blank_pattern", "sewing_station")) {
            var recipe = recipes.byKey(Bapp.id(name)).orElseThrow().value();
            h.assertTrue(
                    recipe.getResultItem(h.getLevel().registryAccess())
                            .is(BuiltInRegistries.ITEM.get(Bapp.id(name))),
                    "recipe " + name);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void supportAndDrops(GameTestHelper h) {
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.OAK_SLAB);
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var item = Bapp.PLUSHIES.get("hina");
        var stack = new ItemStack(item, 2);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("test"));
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter(), Direction.UP, base, false);
        stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
        var state = h.getBlockState(pos);
        h.assertTrue(
                state.is(item.getBlock())
                        && state.getValue(PlushBlock.LOWERED)
                        && stack.getCount() == 1,
                "slab placement");
        var at = h.absolutePos(pos);
        var drops = Block.getDrops(state, h.getLevel(), at, h.getLevel().getBlockEntity(at));
        h.assertTrue(
                drops.size() == 1
                        && drops.getFirst().getCount() == 1
                        && ItemStack.isSameItemSameComponents(stack, drops.getFirst()),
                "drops preserve components");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void specialPatterns(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        Patterns.press(p, Bapp.PLUSHIES.get("ayane"), false);
        h.assertTrue(Patterns.known(p, "ayane-ii"), "map");
        p.isInPowderSnow = true;
        Patterns.press(p, Bapp.PLUSHIES.get("koyuki"), false);
        h.assertTrue(Patterns.known(p, "koyuki-ice"), "powder snow");
        var cart = new net.minecraft.world.entity.vehicle.Minecart(world, 0, 0, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.PLUSHIES.get("yuuka")));
        p.startRiding(cart, true);
        Patterns.held(p);
        p.stopRiding();
        h.assertTrue(Patterns.known(p, "yuuka-motors"), "minecart");
        var origin = h.absolutePos(new BlockPos(1, 1, 1));
        long tick = world.getGameTime();
        world.gameEvent(
                null, net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY, origin);
        h.runAfterDelay(
                4,
                () ->
                        world.gameEvent(
                                null,
                                net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY,
                                origin));
        h.runAfterDelay(
                8,
                () -> {
                    world.gameEvent(
                            null,
                            net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY,
                            origin);
                    var dance = Music.at(world, origin);
                    h.assertTrue(dance.beat() > 0 && dance.start() >= tick, "note block clock");
                    Patterns.press(p, Bapp.PLUSHIES.get("hoshino"), dance.beat() > 0);
                    h.assertTrue(Patterns.known(p, "hoshino-classic"), "dancing");
                    h.succeed();
                });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void worldGuard(GameTestHelper h) throws Exception {
        var dir = java.nio.file.Files.createTempDirectory(java.nio.file.Path.of("."), "bapp-guard");
        Bapp.checkWorld(dir);
        for (String suffix : java.util.List.of("_companions.dat", "_journal")) {
            var marker = java.nio.file.Files.createFile(dir.resolve(Bapp.ID + suffix));
            boolean blocked = false;
            try {
                Bapp.checkWorld(dir);
            } catch (IllegalStateException expected) {
                blocked = true;
            }
            h.assertTrue(blocked, "must reject " + suffix);
            java.nio.file.Files.delete(marker);
        }
        java.nio.file.Files.delete(dir);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void distancesAndVisits(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.PLUSHIES.get("aru")));
        Patterns.explosionAt(p, 65);
        h.assertTrue(!Patterns.known(p, "aru-shocked"), "outside explosion radius");
        Patterns.explosionAt(p, 64);
        h.assertTrue(Patterns.known(p, "aru-shocked"), "inclusive explosion radius");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.PLUSHIES.get("hoshino")));
        for (String biome : java.util.List.of("forest", "desert", "forest"))
            Patterns.visit(p, net.minecraft.resources.ResourceLocation.withDefaultNamespace(biome));
        h.assertTrue(!Patterns.known(p, "hoshino-wandering"), "duplicate visit");
        Patterns.visit(p, net.minecraft.resources.ResourceLocation.withDefaultNamespace("plains"));
        h.assertTrue(Patterns.known(p, "hoshino-wandering"), "three biomes");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void scrolling(GameTestHelper h) {
        for (int size : new int[] {1, 17, 18, 19, 34, 36, 37, 54, 1000}) {
            int max = SewingGrid.lastPage(size);
            var seen = new java.util.BitSet();
            for (int page = 0; page <= max; page++)
                for (int i = 0; i < SewingGrid.PAGE; i++) {
                    int expected = page * SewingGrid.PAGE + i;
                    int actual = SewingGrid.cell(i % 9 * 20, i / 9 * 22, page, size);
                    h.assertTrue(
                            actual == (expected < size ? expected : -1),
                            "viewport index " + expected);
                    if (actual >= 0) seen.set(actual);
                }
            h.assertTrue(
                    seen.cardinality() == size
                            && SewingGrid.cell(0, 44, max, size) == -1
                            && SewingGrid.cell(180, 0, max, size) == -1
                            && SewingGrid.cell(0, 0, max + 1, size) == -1,
                    "directory size " + size);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void materials(GameTestHelper h) {
        var cost =
                new SewingCosts.Cost(
                        new SewingCosts.Need(java.util.List.of(Items.PAPER), 5),
                        new SewingCosts.Need(java.util.List.of(Items.STRING, Items.FEATHER), 3));
        var book =
                new SewingCosts.Book(
                        new SewingCosts.Cost(cost.second(), cost.first()),
                        java.util.Map.of("hina", cost));
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            SewingMenu.CODEC.encode(buf, book);
            h.assertTrue(
                    SewingMenu.CODEC.decode(buf).equals(book) && !buf.isReadable(),
                    "material snapshot");
            buf.clear();
            buf.writeUtf("wrong-catalogue");
            SewingWire.write(buf, book);
            boolean mismatch = false;
            try {
                SewingMenu.CODEC.decode(buf);
            } catch (IllegalArgumentException expected) {
                mismatch = true;
            }
            h.assertTrue(mismatch, "reject incompatible catalogue");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    private static VariantRules.Rule parse(String json, int version) {
        return Patterns.parse(
                "yuuka-motors",
                "yuuka",
                com.google.gson.JsonParser.parseString(json).getAsJsonObject(),
                version);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void configurableEvents(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var press =
                parse(
                                """
                {"trigger":"press","match":"all","conditions":["music","offhand"],"item":"minecraft:map"}
                """,
                                2)
                        .press();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        h.assertTrue(press.matches(p, true) && !press.matches(p, false), "v2 composite press");
        var ride =
                parse(
                                """
                {"trigger":"event","action":"ride","value":"chest_raft","match":"all","conditions":{"moving":true}}
                """,
                                3)
                        .event();
        var boat = net.minecraft.world.entity.EntityType.CHEST_BOAT.create(h.getLevel());
        boat.setVariant(net.minecraft.world.entity.vehicle.Boat.Type.BAMBOO);
        h.assertTrue(!ride.sampled(p, ItemStack.EMPTY), "on foot");
        p.startRiding(boat, true);
        h.assertTrue(!ride.sampled(p, ItemStack.EMPTY), "stationary raft");
        boat.setDeltaMovement(.3, 0, 0);
        h.assertTrue(ride.sampled(p, ItemStack.EMPTY), "moving chest raft");
        p.stopRiding();
        boolean refused = false;
        try {
            parse(
                    """
                {"trigger":"event","action":"hold","match":"all","conditions":{"pinned":true}}
                """,
                    3);
        } catch (IllegalArgumentException expected) {
            refused = expected.getMessage().contains("yuuka-motors");
        }
        h.assertTrue(refused, "unsupported event must identify the design");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partnerSewing(GameTestHelper h) {
        var world = h.getLevel();
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION);
        p.setPos(h.absolutePos(pos).getCenter());
        var inv = p.getInventory();
        var menu = new SewingMenu(2, inv, ContainerLevelAccess.create(world, h.absolutePos(pos)));
        var ledger = FabricLedger.get(world);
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
                FabricLedger.get(world.getServer().getLevel(net.minecraft.world.level.Level.NETHER))
                        == ledger,
                "one ledger across dimensions");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void offhandRegistration(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = FabricLedger.get(h.getLevel());
        int before = ledger.size();
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina"), 3);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Fabric"));
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE));
        h.assertTrue(
                !FabricPartners.adopt(p) && stack.getCount() == 3 && ledger.size() == before,
                "full inventory");
        inv.setItem(4, ItemStack.EMPTY);
        h.assertTrue(FabricPartners.adopt(p) && !FabricPartners.adopt(p), "explicit once");
        var partner = p.getOffhandItem();
        h.assertTrue(
                inv.getItem(4).getCount() == 2
                        && FabricPartners.standard(inv.getItem(4))
                        && ledger.matches(partner)
                        && partner.getHoverName().getString().equals("Fabric")
                        && !partner.get(DataComponents.CUSTOM_DATA).contains(Bapp.ID + ":maker"),
                "split and preserve");
        var duplicate = partner.copy();
        inv.setItem(5, duplicate);
        h.assertTrue(!FabricPartners.canPlace(h.getLevel(), p, partner), "duplicate in inventory");
        inv.setItem(5, ItemStack.EMPTY);
        var fake = partner.copy();
        net.minecraft.world.item.component.CustomData.update(
                DataComponents.CUSTOM_DATA,
                fake,
                tag -> tag.putUUID(CompanionIdentity.HOLDER, java.util.UUID.randomUUID()));
        h.assertTrue(!ledger.matches(fake) && !FabricPartners.standard(fake), "owner mismatch");
        var broken = partner.copy();
        net.minecraft.world.item.component.CustomData.update(
                DataComponents.CUSTOM_DATA, broken, tag -> tag.remove(CompanionIdentity.SERIAL));
        h.assertTrue(
                !FabricPartners.canPlace(h.getLevel(), p, broken)
                        && !FabricPartners.standard(broken)
                        && ledger.size() == before + 1,
                "partial identity");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partnerPlacement(GameTestHelper h) {
        var world = h.getLevel();
        var ledger = FabricLedger.get(world);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        var base = h.absolutePos(pos.below());
        var hit = new BlockHitResult(base.getCenter().add(0, .5, 0), Direction.UP, base, false);
        for (var mode : java.util.List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            var p = h.makeMockPlayer(mode);
            var partner = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
            var id = FabricPartners.id(partner);
            var copy = partner.copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, partner);
            partner.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
            var doll = (PlushEntity) world.getBlockEntity(h.absolutePos(pos));
            h.assertTrue(
                    partner.isEmpty()
                            && doll != null
                            && doll.validPlacement()
                            && id.equals(FabricPartners.id(doll.copy())),
                    "one placed original " + mode);
            h.assertTrue(
                    !FabricPartners.canPlace(world, p, copy)
                            && !doll.getUpdateTag(world.registryAccess()).contains("stack"),
                    "placed duplicate and sync privacy");
            var drops = Block.getDrops(h.getBlockState(pos), world, h.absolutePos(pos), doll);
            h.assertTrue(
                    drops.size() == 1 && id.equals(FabricPartners.id(drops.getFirst())),
                    "one drop");
            if (p.getAbilities().instabuild) {
                h.assertTrue(
                        FabricPartners.numbered(p.getMainHandItem())
                                && !id.equals(FabricPartners.id(p.getMainHandItem())),
                        "creative block copy separated");
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            p.setShiftKeyDown(true);
            h.useBlock(pos, p);
            h.assertTrue(
                    !ledger.placed(id)
                            && h.getBlockState(pos).isAir()
                            && p.getInventory().items.stream()
                                            .filter(stack -> id.equals(FabricPartners.id(stack)))
                                            .count()
                                    == 1,
                    "one retrieved original " + mode);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partnerRestart(GameTestHelper h) throws Exception {
        var world = h.getLevel();
        var ledger = FabricLedger.get(world);
        var dir =
                world.getServer()
                        .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                        .resolve("data");
        var probe = dir.resolve("bapp_fabric_gametest_probe.dat");
        if (java.nio.file.Files.exists(probe)) {
            var prior =
                    net.minecraft.nbt.NbtIo.readCompressed(
                            probe, net.minecraft.nbt.NbtAccounter.create(65536));
            var stack = ItemStack.parse(world.registryAccess(), prior).orElseThrow();
            h.assertTrue(ledger.matches(stack), "previous process UUID, owner and role");
            com.mojang.logging.LogUtils.getLogger()
                    .info("BAPP Fabric verified previous process identity");
        } else {
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var partner = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), true);
            net.minecraft.nbt.NbtIo.writeCompressed(
                    (net.minecraft.nbt.CompoundTag) partner.save(world.registryAccess()), probe);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void damagedPlacement(GameTestHelper h) {
        var world = h.getLevel();
        var registry = world.registryAccess();
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").getBlock());
        var at = h.absolutePos(pos);
        var doll = (PlushEntity) world.getBlockEntity(at);
        var invalid = new net.minecraft.nbt.CompoundTag();
        var wrong = new ItemStack(Bapp.PLUSHIES.get("shiroko")).save(registry);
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
        var ledger = FabricLedger.get(world);
        int before =
                ledger.save(new net.minecraft.nbt.CompoundTag(), registry)
                        .getCompound("quarantine")
                        .size();
        h.setBlock(pos, Blocks.AIR);
        var after =
                ledger.save(new net.minecraft.nbt.CompoundTag(), registry)
                        .getCompound("quarantine");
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

    private static void reject(GameTestHelper h, java.nio.file.Path dir, String reason) {
        boolean blocked = false;
        try {
            Bapp.checkWorld(dir);
        } catch (IllegalStateException ex) {
            blocked = true;
        }
        h.assertTrue(blocked, reason);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void ledgerSafety(GameTestHelper h) throws Exception {
        var dir =
                java.nio.file.Files.createTempDirectory(java.nio.file.Path.of("."), "ledger-test-");
        var target = dir.resolve(FabricLedger.NAME + ".dat");
        var marker = dir.resolve(FabricLedger.NAME + ".id");
        var registry = h.getLevel().registryAccess();
        var fixer = net.minecraft.util.datafix.DataFixers.getDataFixer();
        var storage =
                new net.minecraft.world.level.storage.DimensionDataStorage(
                        dir.toFile(), fixer, registry);
        var ledger = FabricLedger.open(storage, dir);
        var id = java.util.UUID.randomUUID();
        var owner = java.util.UUID.randomUUID();
        ledger.register(id, owner, "hina");
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina"));
        CompanionIdentity.protect(stack);
        net.minecraft.world.item.component.CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> {
                    tag.putUUID(CompanionIdentity.SERIAL, id);
                    tag.putUUID(CompanionIdentity.HOLDER, owner);
                });
        var position = h.absolutePos(new BlockPos(1, 1, 1));
        ledger.place(stack, h.getLevel(), position);
        storage.save();
        Bapp.checkWorld(dir);
        var second =
                new net.minecraft.world.level.storage.DimensionDataStorage(
                        dir.toFile(), fixer, registry);
        var restored = FabricLedger.open(second, dir);
        h.assertTrue(
                restored.matches(stack) && restored.at(id, h.getLevel(), position),
                "anchor after disk reload");
        boolean duplicate = false;
        try {
            restored.register(id, java.util.UUID.randomUUID(), "hina");
        } catch (IllegalStateException expected) {
            duplicate = true;
        }
        h.assertTrue(duplicate && restored.matches(stack), "cannot overwrite owner");
        restored.remove(id, h.getLevel(), position.above());
        h.assertTrue(restored.placed(id), "wrong location cannot clear anchor");
        restored.remove(id, h.getLevel(), position);
        second.save();
        Bapp.checkWorld(dir);
        var original = java.nio.file.Files.readAllBytes(target);
        var root =
                net.minecraft.nbt.NbtIo.readCompressed(
                        target, net.minecraft.nbt.NbtAccounter.create(1048576));
        h.assertTrue(
                root.getCompound("data").getCompound("anchors").isEmpty(), "persist retrieval");
        var future = root.copy();
        future.getCompound("data").putInt("storage_schema", 99);
        net.minecraft.nbt.NbtIo.writeCompressed(future, target);
        reject(h, dir, "future schema");
        root.getCompound("data")
                .getCompound("identities")
                .getCompound(id.toString())
                .remove("owner");
        net.minecraft.nbt.NbtIo.writeCompressed(root, target);
        reject(h, dir, "missing owner");
        java.nio.file.Files.write(target, new byte[] {1, 2, 3});
        reject(h, dir, "truncated file");
        h.assertTrue(java.nio.file.Files.size(target) == 3, "never replace invalid file");
        java.nio.file.Files.write(target, original);
        java.nio.file.Files.writeString(marker, java.util.UUID.randomUUID().toString());
        reject(h, dir, "wrong world");
        java.nio.file.Files.delete(target);
        reject(h, dir, "missing ledger");
        boolean refused = false;
        try {
            FabricLedger.fresh(target);
        } catch (IllegalStateException expected) {
            refused = true;
        }
        h.assertTrue(refused, "no empty fallback");
        java.nio.file.Files.delete(marker);
        java.nio.file.Files.delete(dir);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void profileGrowth(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var partner = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        PartnerLife.second(p, partner, dev.bapp.core.Bond.Mode.HELD, 12);
        PartnerLife.second(p, partner, dev.bapp.core.Bond.Mode.HOTBAR, 12);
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
                PartnerLife.profile(p, new ItemStack(Bapp.PLUSHIES.get("hina"))) == null,
                "plain has no profile");
        var saved =
                FabricLedger.get(h.getLevel())
                        .save(new net.minecraft.nbt.CompoundTag(), h.getLevel().registryAccess());
        var loaded = new FabricLedger(saved);
        h.assertTrue(
                loaded.identity(FabricPartners.id(partner))
                        .getCompound("profiles")
                        .getCompound(p.getUUID().toString())
                        .equals(r),
                "profile persisted");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void upgrade(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var doll = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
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
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, doll);
        PartnerLife.profile(p, doll).putInt("bond", dev.bapp.core.Bond.MAX);
        PartnerBuffs.apply(p);
        h.assertTrue(
                p.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED).getAmplifier()
                        == 2,
                "worn speed");
        h.assertTrue(PartnerBuffs.install(p, doll, "resistance"), "free switch");
        PartnerBuffs.apply(p);
        h.assertTrue(
                !p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED)
                        && p.getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE)
                                        .getAmplifier()
                                == 1,
                "cap");
        PartnerBuffs.install(p, doll, "off");
        PartnerBuffs.apply(p);
        h.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE), "off");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rescue(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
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
        boolean death =
                net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DEATH
                        .invoker()
                        .allowDeath(p, p.damageSources().generic(), 30);
        h.assertTrue(
                !death
                        && p.getHealth() == 1
                        && !PartnerRescue.charged(stack)
                        && !PartnerRescue.rescue(p, p.damageSources().generic())
                        && p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE)
                        && PartnerLife.profile(p, stack).getLong("rescue") == 1,
                "rescue once");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void parcels(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var b =
                new net.minecraft.server.level.ServerPlayer(
                        world.getServer(),
                        world,
                        new com.mojang.authlib.GameProfile(
                                java.util.UUID.randomUUID(), "BappReceiver"),
                        net.minecraft.server.level.ClientInformation.createDefault()) {
                    @Override
                    public void sendSystemMessage(Component c) {}
                };
        var ledger = FabricLedger.get(world);
        var stack = FabricPartners.enroll(a, new ItemStack(Bapp.PLUSHIES.get("hina")), true);
        var id = FabricPartners.id(stack);
        PartnerRescue.charge(a, stack, new ItemStack(Items.TOTEM_OF_UNDYING));
        PartnerLife.profile(a, stack).putInt("bond", 12345);
        a.setItemInHand(InteractionHand.OFF_HAND, stack);
        var box = new ItemStack(Bapp.GIFT, 3);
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
        var copy =
                new FabricLedger(
                        ledger.save(new net.minecraft.nbt.CompoundTag(), world.registryAccess()));
        h.assertTrue(
                !copy.matches(stack) && copy.parcels.contains(id.toString()), "persist escrow");
        for (int i = 0; i < 36; i++) b.getInventory().setItem(i, new ItemStack(Items.STONE));
        h.assertTrue(!PartnerMail.claim(b, id), "full inventory");
        b.getInventory().removeItemNoUpdate(3);
        h.assertTrue(PartnerMail.claim(b, id) && !PartnerMail.claim(b, id), "single delivery");
        var sentPage = new net.minecraft.nbt.CompoundTag();
        sentPage.putBoolean("gifted", true);
        TabletPages.partners(a, 0, sentPage);
        var former = sentPage.getList("rows", 10).getCompound(0);
        h.assertTrue(
                former.getBoolean("away")
                        && id.equals(former.getUUID("id"))
                        && !former.contains("history"),
                "former holder can read only personal memories");
        sentPage.putBoolean("carried", true);
        TabletPages.partners(a, 0, sentPage);
        h.assertTrue(sentPage.getList("rows", 10).isEmpty(), "sent away is not carried");
        var received = b.getInventory().getItem(3);
        h.assertTrue(
                id.equals(FabricPartners.id(received))
                        && PartnerRescue.charged(received)
                        && PartnerLife.owned(b, received)
                        && !PartnerLife.owned(a, stack)
                        && PartnerLife.profile(b, received).getInt("bond") != 12345
                        && ledger.history.getList(b.getUUID().toString(), 10).size() == 1,
                "transfer state");
        b.getInventory().removeItemNoUpdate(3);
        b.setItemInHand(InteractionHand.OFF_HAND, received);
        b.getInventory().setItem(0, new ItemStack(Bapp.GIFT));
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void recovery(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var ledger = FabricLedger.get(world);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var id = FabricPartners.id(stack);
        var drop = new net.minecraft.world.entity.item.ItemEntity(world, 0, 70, 0, stack);
        h.assertTrue(
                !drop.hurt(p.damageSources().cactus(), 10) && !drop.isRemoved(), "protected drop");
        var tag = drop.saveWithoutId(new net.minecraft.nbt.CompoundTag());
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
        var falling =
                new net.minecraft.world.entity.item.ItemEntity(
                        world, 0, world.getMinBuildHeight() - 70, 0, other);
        falling.tick();
        h.assertTrue(
                falling.isRemoved() && PartnerRecovery.deliver(p) && !PartnerRecovery.deliver(p),
                "void returns once");
        var returned = p.getInventory().getItem(0);
        PartnerRecovery.death(p);
        h.assertTrue(!returned.isEmpty() && ledger.matches(returned), "low bond");
        PartnerLife.profile(p, returned).putInt("bond", dev.bapp.core.Bond.MAX);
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
        var stale = new net.minecraft.world.entity.item.ItemEntity(world, 0, 70, 0, stack);
        int before =
                ledger.save(new net.minecraft.nbt.CompoundTag(), world.registryAccess())
                        .getCompound("quarantine")
                        .size();
        h.assertTrue(
                PartnerRecovery.expiring(stale, false)
                        && !PartnerMail.claim(p, id)
                        && ledger.save(new net.minecraft.nbt.CompoundTag(), world.registryAccess())
                                        .getCompound("quarantine")
                                        .size()
                                == before + 1,
                "quarantine stale receipt");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restartEscrow(GameTestHelper h) throws Exception {
        var world = h.getLevel();
        var ledger = FabricLedger.get(world);
        var probe =
                world.getServer()
                        .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                        .resolve("data/bapp_fabric_mail_probe.dat");
        if (java.nio.file.Files.exists(probe)) {
            var data =
                    net.minecraft.nbt.NbtIo.readCompressed(
                            probe, net.minecraft.nbt.NbtAccounter.create(65536));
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
            com.mojang.logging.LogUtils.getLogger()
                    .info("BAPP Fabric verified previous process escrow");
        } else {
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
            h.assertTrue(
                    PartnerMail.reserve(
                            world, stack, new net.minecraft.nbt.CompoundTag(), p.getUUID(), "auto"),
                    "queue");
            var data = new net.minecraft.nbt.CompoundTag();
            data.putUUID("serial", FabricPartners.id(stack));
            net.minecraft.nbt.NbtIo.writeCompressed(data, probe);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void interruptedClaim(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var ledger = FabricLedger.get(world);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var id = FabricPartners.id(stack);
        var m = new net.minecraft.nbt.CompoundTag();
        h.assertTrue(PartnerMail.reserve(world, stack, m, p.getUUID(), "lost"), "escrow");
        var token = java.util.UUID.randomUUID();
        m.putUUID("ticket", token);
        var copy =
                new FabricLedger(
                        ledger.save(new net.minecraft.nbt.CompoundTag(), world.registryAccess()));
        h.assertTrue(
                copy.automatic.get(p.getUUID()).contains(id)
                        && !PartnerMail.claim(p, id)
                        && p.getInventory().isEmpty(),
                "missing item must not be minted");
        p.getInventory().setItem(0, stack);
        h.assertTrue(!PartnerMail.claim(p, id), "unproven original held");
        net.minecraft.world.item.component.CustomData.update(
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void mailFormat(GameTestHelper h) {
        var provider = h.getLevel().registryAccess();
        var data = new FabricLedger().save(new net.minecraft.nbt.CompoundTag(), provider);
        data.remove("parcels");
        try {
            new FabricLedger(data);
            h.fail("partial v2");
        } catch (IllegalStateException expected) {
            h.assertTrue(expected.getMessage().contains("mail"), "missing mailbox");
        }
        data.remove("history");
        data.putInt("storage_schema", 1);
        data.putInt("minimum_reader", 1);
        var migrated = new FabricLedger(data).save(new net.minecraft.nbt.CompoundTag(), provider);
        h.assertTrue(
                migrated.getInt("storage_schema") == 2
                        && migrated.contains("history", 10)
                        && migrated.contains("parcels", 10)
                        && migrated.getUUID("world").equals(data.getUUID("world")),
                "read v1");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void deathHook(GameTestHelper h) {
        var world = h.getLevel();
        var p =
                new net.minecraft.world.entity.player.Player(
                        world,
                        h.absolutePos(BlockPos.ZERO),
                        0,
                        new com.mojang.authlib.GameProfile(
                                java.util.UUID.randomUUID(), "BappDeath")) {
                    public boolean isCreative() {
                        return false;
                    }

                    public boolean isSpectator() {
                        return false;
                    }

                    void dropForTest() {
                        dropEquipment();
                    }
                };
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), true);
        PartnerLife.profile(p, stack).putInt("bond", dev.bapp.core.Bond.MAX);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        p.dropForTest();
        h.assertTrue(
                p.getInventory().isEmpty()
                        && PartnerRecovery.deliver(p)
                        && FabricPartners.id(stack)
                                .equals(FabricPartners.id(p.getInventory().getItem(0))),
                "death hook");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletSession(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var id = Bapp.id("schale_tablet");
        var grid =
                net.minecraft.world.item.crafting.CraftingInput.of(
                        2,
                        1,
                        java.util.List.of(new ItemStack(Bapp.PATTERN), new ItemStack(Items.BOOK)));
        var recipe =
                world.getRecipeManager()
                        .getRecipeFor(
                                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, world)
                        .orElseThrow();
        var tablet = recipe.value().assemble(grid, world.registryAccess());
        h.assertTrue(
                id.equals(recipe.id())
                        && id.equals(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                                        Bapp.TABLET))
                        && tablet.is(Bapp.TABLET)
                        && tablet.getCount() == 1
                        && tablet.getMaxStackSize() == 1,
                "tablet registry and crafting");
        p.setItemInHand(InteractionHand.MAIN_HAND, tablet);
        var home = TabletNetwork.start(p);
        var request =
                new TabletNetwork.Request(
                        home.token(), TabletNetwork.Op.HOME, TabletNetwork.NONE, 0, "", "", 0);
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void studentDirectory(GameTestHelper h) throws Exception {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hina")));
        var home = TabletNetwork.start(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertTrue(
                home.data().getCompound("owned").contains("hina")
                        && !Patterns.known(p, "hina")
                        && Patterns.collected(p, "hina"),
                "collection separate from pattern");
        h.assertTrue(
                Patterns.student("hoshino-wandering").equals("hoshino"), "variant inheritance");
        for (var id : RoleLifecycle.designs()) {
            var base = Patterns.student(id);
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletSharedUi(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var id = FabricPartners.id(stack);
        var home = TabletNetwork.start(p);
        h.assertTrue(
                home.data().getInt("homeTotal") == 1
                        && home.data().getString("featured").equals("hina"),
                "home");
        var roster = new TabletRoster(() -> java.util.List.of("hina"));
        roster.refine(TabletRoster.School.GEHENNA, key -> true, java.util.Set.of("hina"));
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
                denied.data().getString("action").equals("failed")
                        && FabricPartners.numbered(stack),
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
                        && FabricPartners.standard(p.getOffhandItem()),
                "confirmed once");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletPartners(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hina"), 2));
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
        var id = FabricPartners.id(p.getOffhandItem());
        var rows = view.data().getList("rows", 10);
        h.assertTrue(
                view.data().getUUID("partner").equals(id)
                        && rows.size() == 1
                        && rows.getCompound(0).getUUID("id").equals(id)
                        && !rows.getCompound(0).contains("profiles")
                        && p.getInventory().getItem(0).getCount() == 1,
                "register and list");
        for (int i = 0; i < 32; i++)
            FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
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
        h.assertTrue(FabricPartners.manage(p, id, false), "erase from paginated roster");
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletMail(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var id = FabricPartners.id(stack);
        var world = h.getLevel();
        var mail = new net.minecraft.nbt.CompoundTag();
        mail.putString("color", "red");
        mail.putString("note", "<click>literal");
        var to = java.util.UUID.randomUUID();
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
                        && id.equals(FabricPartners.id(p.getInventory().getItem(1))),
                "claim once");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void particleResources(GameTestHelper h) throws Exception {
        for (var name : java.util.List.of("note", "star")) {
            var type = name.equals("star") ? Bapp.STAR : Bapp.NOTE;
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
                                && com.google.gson.JsonParser.parseString(
                                                new String(
                                                        json.readAllBytes(),
                                                        java.nio.charset.StandardCharsets.UTF_8))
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
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            var event = new RescueBurst(413, 0x58ccfa);
            RescueBurst.CODEC.encode(buf, event);
            h.assertTrue(
                    event.equals(RescueBurst.CODEC.decode(buf)) && !buf.isReadable(),
                    "rescue particle event");
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletResources(GameTestHelper h) throws Exception {
        for (String key :
                java.util.List.of(
                        "roster", "partners", "office", "compose", "preferences", "goals")) {
            try (var icon =
                    Bapp.class.getResourceAsStream(
                            "/assets/" + Bapp.ID + "/textures/gui/apps/" + key + ".png")) {
                h.assertTrue(icon != null && icon.read() == 137, "app " + key);
            }
        }
        var plushTag =
                net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ITEM, Bapp.id("plushies"));
        for (var entry : Bapp.PLUSHIES.entrySet())
            h.assertTrue(
                    new ItemStack(entry.getValue()).is(plushTag),
                    "missing plush tag " + entry.getKey());
        h.assertTrue(!new ItemStack(Bapp.TABLET).is(plushTag), "tablet is not a plush");
        var goals = h.getLevel().getServer().getAdvancements();
        for (String name :
                java.util.List.of(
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
                        "trade"))
            h.assertTrue(goals.get(Bapp.id("companions/" + name)) != null, "missing goal " + name);
        h.assertTrue(goals.get(Bapp.id("companions/pin")) != null, "pin goal");
        for (String name :
                java.util.List.of(
                        "sewing_station",
                        "blank_pattern",
                        "gift_box",
                        "schale_tablet",
                        "pose_pin",
                        "action_controller"))
            h.assertTrue(
                    goals.get(Bapp.id("recipes/misc/" + name)) != null,
                    "missing recipe advancement " + name);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tabletIsolation(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var world = h.getLevel();
        var other =
                new net.minecraft.world.entity.player.Player(
                        world,
                        BlockPos.ZERO,
                        0,
                        new com.mojang.authlib.GameProfile(
                                java.util.UUID.randomUUID(), "BappViewer")) {
                    public boolean isCreative() {
                        return false;
                    }

                    public boolean isSpectator() {
                        return false;
                    }
                };
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        var partner = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var id = FabricPartners.id(partner);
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void heldPress(GameTestHelper h) {
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").getBlock());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        h.assertTrue(doll.begin(player), "begin");
        long start = doll.press.start();
        doll.refresh(java.util.UUID.randomUUID(), false, start + 1);
        doll.refresh(player.getUUID(), true, start + 6);
        doll.expire(start + 12);
        h.assertTrue(
                doll.press.holding() && doll.press.squash(start + 12, 0).height() < .7, "held");
        var snapshot = doll.getUpdateTag(h.getLevel().registryAccess());
        h.assertTrue(
                snapshot.getLong("press") == start
                        && snapshot.getLong("release") == -1
                        && !snapshot.contains("stack"),
                "clock only");
        doll.expire(start + 16);
        h.assertTrue(
                !doll.press.holding()
                        && doll.press.squash(start + 20, 0).height() > 1
                        && doll.press.squash(start + 60, 0).height() == 1,
                "timeout and rebound");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void actionWheel(GameTestHelper h) {
        var world = h.getLevel();
        var player =
                new net.minecraft.server.level.ServerPlayer(
                        world.getServer(),
                        world,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Wheel"),
                        net.minecraft.server.level.ClientInformation.createDefault());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.ACTION_CONTROLLER));
        var stack = new ItemStack(Bapp.PLUSHIES.get("rio"));
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        var offer = ActionWheel.offer(player, null);
        player.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
        h.assertTrue(!ActionWheel.choose(player, offer.token(), "sakurono_rio"), "swapped stack");
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        var next = ActionWheel.offer(player, null);
        h.assertTrue(
                ActionWheel.choose(player, next.token(), "sakurono_rio")
                        && !ActionWheel.choose(player, next.token(), "default")
                        && FabricPartners.standard(stack),
                "single-use token");
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos, Bapp.PLUSHIES.get("rio").getBlock());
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void layersAndEquipment(GameTestHelper h) throws Exception {
        var wearer = h.makeMockPlayer(GameType.SURVIVAL);
        for (String id : RoleLifecycle.designs()) {
            var stack = new ItemStack(Bapp.PLUSHIES.get(id));
            h.assertTrue(
                    wearer.getEquipmentSlotForItem(stack)
                            == net.minecraft.world.entity.EquipmentSlot.HEAD,
                    "head " + id);
            try (var in =
                    Bapp.class.getResourceAsStream(
                            "/assets/" + Bapp.ID + "/models/item/" + id + ".json")) {
                var model =
                        com.google.gson.JsonParser.parseReader(
                                        new java.io.InputStreamReader(
                                                in, java.nio.charset.StandardCharsets.UTF_8))
                                .getAsJsonObject();
                h.assertTrue(model.getAsJsonObject("display").has("head"), "head transform " + id);
            }
        }
        h.assertTrue(
                Bapp.class.getResource(
                                "/assets/"
                                        + Bapp.ID
                                        + "/models/block/layers/koyuki-ice/translucent.json")
                        != null,
                "ice overlay");
        var policy = dev.bapp.core.FeedbackPolicy.Density.STANDARD;
        h.assertTrue(
                policy.allowance(6, 0, 0, 4) == 0
                        && policy.allowance(6, 1, 4, 4) == 0
                        && policy.allowance(6, 1, 0, 4) == 1,
                "particle cap");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void poseParity(GameTestHelper h) {
        var samples = new dev.bapp.core.Dance.Samples();
        for (int frame = 0; frame < 120; frame++)
            for (int i = 0; i < 128; i++) {
                var d = new dev.bapp.core.Dance(i % 8, 10, frame < 64 ? -1 : 64);
                float partial = (frame % 3) / 3f;
                h.assertTrue(
                        samples.get(d, frame, partial).equals(d.sample(frame, partial)),
                        "shared clock differs");
            }
        var slides = new dev.bapp.core.MotionClip.Samples();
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void voiceCue(GameTestHelper h) {
        var b =
                new net.minecraft.network.RegistryFriendlyByteBuf(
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
        var policy = new dev.bapp.core.FeedbackPolicy();
        var empty =
                new dev.bapp.core.FeedbackPolicy.Candidate(
                        "chat", false, 0, 0, java.util.List.of());
        h.assertTrue(policy.choose(0, false, java.util.List.of(empty)).isEmpty(), "silent pack");
        policy.started(1, false);
        h.assertTrue(
                !policy.allow(2, false, false) && policy.allow(2, true, true), "rescue priority");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void captions(GameTestHelper h) {
        var data =
                com.google.gson.JsonParser.parseString(
                                """
            {"version":1,"entries":[{"id":"a","category":"chat","sound":"voice/hina/a",
             "captions":{"en_us":"test","zh_cn":"test","ja_jp":"test","ko_kr":"test"}}]}
            """)
                        .getAsJsonObject();
        var lines = StudentCatalog.library(data, java.util.List.of());
        var inherit =
                com.google.gson.JsonParser.parseString("{\"version\":1,\"mode\":\"extend\"}")
                        .getAsJsonObject();
        h.assertTrue(
                StudentCatalog.library(inherit, lines).getFirst().captions().size() == 4
                        && Patterns.student("beena").equals("hina"),
                "four captions and inheritance");
        h.assertTrue(
                StudentCatalog.legacy(key -> java.util.List.of("voice/hina/a"))
                        .getFirst()
                        .captions()
                        .isEmpty(),
                "do not invent captions for legacy sound events");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void voiceLibrary(GameTestHelper h) {
        var lines = StudentCatalog.legacy(k -> java.util.List.of("voice/shared", "voice/" + k));
        h.assertTrue(
                lines.size() == StudentCatalog.ACTIONS.size() + 1, "legacy event deduplication");
        var clear =
                com.google.gson.JsonParser.parseString("{\"version\":1,\"entries\":[]}")
                        .getAsJsonObject();
        h.assertTrue(
                StudentCatalog.library(clear, lines).isEmpty()
                        && StudentCatalog.library(null, lines).equals(lines),
                "explicit empty versus missing library");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void snapshot(GameTestHelper h) {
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

    private static BlockEntity place(GameTestHelper h, String id, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var device = h.getLevel().getBlockEntity(pos);
        h.assertTrue(device != null, "missing device " + id);
        return device;
    }

    // Real optional mods in a dedicated fixture. Set server state only, without audio URLs.
    @GameTest(template = EMPTY_STRUCTURE, batch = "music")
    public void devices(GameTestHelper h) throws ReflectiveOperationException {
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        var probe = new ExternalMusic();
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        boolean net = loader.isModLoaded("netmusic"), imp = loader.isModLoaded("iammusicplayer");
        if (Boolean.getBoolean("bapp.musicFixtures"))
            h.assertTrue(net && imp, "missing music fixtures");
        h.assertTrue(probe.sample(world, pos, 0) == Dance.IDLE, "unexpected active music");
        if (net) {
            var player = place(h, "netmusic:music_player", pos.east());
            var start = player.getClass().getMethod("setPlay", boolean.class);
            var duration = player.getClass().getMethod("setCurrentTime", int.class);
            start.invoke(player, true);
            duration.invoke(player, 300);
            h.assertTrue(probe.sample(world, pos, 8).beat() == 12, "NetMusic start");
            h.assertTrue(probe.sample(world, pos.west(16), 8) == Dance.IDLE, "NetMusic range");
            h.assertTrue(
                    !Music.disc(world, pos, "minecraft:music_disc_cat"),
                    "external source matched disc");
            start.invoke(player, false);
            h.assertTrue(probe.sample(world, pos, 16) == Dance.IDLE, "NetMusic stop");
            world.removeBlock(pos.east(), false);
            var speaker = place(h, "netmusic:big_megaphone", pos.east());
            var tag = new CompoundTag();
            tag.putInt("MaxRange", 4);
            tag.putBoolean("Broadcasting", true);
            speaker.loadCustomOnly(tag, world.registryAccess());
            h.assertTrue(probe.sample(world, pos, 24).beat() == 12, "megaphone start");
            h.assertTrue(probe.sample(world, pos.west(8), 24) == Dance.IDLE, "megaphone range");
            world.removeBlock(pos.east(), false);
            h.assertTrue(probe.sample(world, pos, 32) == Dance.IDLE, "megaphone removal");
        }
        if (imp) {
            probe = new ExternalMusic();
            var box = place(h, "iammusicplayer:boombox", pos.south());
            var play = box.getClass().getMethod("setRingerPlaying", boolean.class);
            box.getClass().getMethod("ringerTick").invoke(box);
            // Empty boxes reject setPlaying(true). Restore only the persisted flag for this tick.
            var data = box.getClass().getMethod("getBoomboxData").invoke(box);
            var tag = new CompoundTag();
            tag.putBoolean("Playing", true);
            data.getClass()
                    .getMethod("load", CompoundTag.class, boolean.class, boolean.class)
                    .invoke(data, tag, true, true);
            box.getClass().getMethod("addRingerInRingManager").invoke(box);
            h.assertTrue(
                    Boolean.TRUE.equals(box.getClass().getMethod("isPlaying").invoke(box)),
                    "IMP fixture flag");
            try {
                h.assertTrue(probe.sample(world, pos, 24).beat() == 12, "IMP start");
                h.assertTrue(probe.sample(world, pos.north(17), 24) == Dance.IDLE, "IMP range");
            } finally {
                play.invoke(box, false);
            }
            h.assertTrue(probe.sample(world, pos, 32) == Dance.IDLE, "IMP stop");
            world.removeBlock(pos.south(), false);
        }
        System.out.println("BAPP music fixture: netmusic=" + net + ", iammusicplayer=" + imp);
        if (!net) {
            h.succeed();
            return;
        }

        var device = place(h, "netmusic:music_player", pos.east());
        device.getClass().getMethod("setPlay", boolean.class).invoke(device, true);
        device.getClass().getMethod("setCurrentTime", int.class).invoke(device, 300);
        var state = Bapp.PLUSHIES.get("hina").getBlock().defaultBlockState();
        var first = new PlushEntity(pos, state);
        var second = new PlushEntity(pos.west(), state);
        h.runAfterDelay(
                10,
                () -> {
                    first.music(world);
                    h.assertTrue(
                            first.clock.beat() == 12 && first.clock.stop() < 0,
                            "active music condition");
                    h.runAfterDelay(
                            8,
                            () -> {
                                second.music(world);
                                h.assertTrue(second.clock.equals(first.clock), "late join clock");
                                var copy = new PlushEntity(pos, state);
                                copy.loadWithComponents(
                                        first.getUpdateTag(world.registryAccess()),
                                        world.registryAccess());
                                h.assertTrue(copy.clock.equals(first.clock), "public sync tag");
                                world.removeBlock(pos.east(), false);
                                h.runAfterDelay(
                                        10,
                                        () -> {
                                            first.music(world);
                                            h.assertTrue(first.clock.stop() >= 0, "stop tail");
                                            h.succeed();
                                        });
                            });
                });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partnerManagement(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), true);
        var id = FabricPartners.id(stack);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        var start = TabletNetwork.start(p);
        var erased =
                TabletNetwork.handle(
                        p,
                        new TabletNetwork.Request(
                                start.token(), TabletNetwork.Op.ERASE, id, 0, "", "", 0));
        h.assertTrue(
                "erased".equals(erased.data().getString("action"))
                        && erased.data().getList("rows", 10).isEmpty(),
                "erased profile still in tablet response");
        PartnerLife.second(p, stack, dev.bapp.core.Bond.Mode.HELD, 1);
        PartnerLife.event(p, stack, "music");
        h.assertTrue(PartnerLife.profile(p, stack) == null, "no passive recreation");
        var hidden =
                TabletNetwork.handle(
                                p,
                                new TabletNetwork.Request(
                                        erased.token(),
                                        TabletNetwork.Op.PARTNERS,
                                        id,
                                        0,
                                        "",
                                        id.toString(),
                                        8))
                        .data();
        h.assertTrue(
                hidden.getInt("homeTotal") == 0
                        && !hidden.contains("featured")
                        && hidden.getInt("partners") == 0
                        && hidden.getList("rows", 10).isEmpty()
                        && id.equals(FabricPartners.id(p.getOffhandItem())),
                "hidden from home and carried search without unlinking");
        PartnerLife.event(p, stack, "hug");
        var restored = new CompoundTag();
        TabletPages.partners(p, 0, restored);
        TabletPages.header(p, restored);
        h.assertTrue(
                PartnerLife.profile(p, stack) != null
                        && restored.getInt("homeTotal") == 1
                        && restored.getList("rows", 10).size() == 1
                        && id.equals(restored.getList("rows", 10).getCompound(0).getUUID("id")),
                "active restart");
        h.assertTrue(
                PartnerMail.reserve(h.getLevel(), stack, new CompoundTag(), p.getUUID(), "lost"),
                "reserve");
        h.assertTrue(!FabricPartners.manage(p, id, true), "no unlink in custody");
        p.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
        p.getOffhandItem().set(DataComponents.CUSTOM_NAME, Component.literal("different"));
        h.assertTrue(!PartnerMail.reconcile(p, id), "reject modified return");
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        h.assertTrue(
                PartnerMail.canReconcile(p, id)
                        && FabricLedger.get(h.getLevel()).inspect(id).contains("desk=")
                        && FabricLedger.get(h.getLevel()).parcels.contains(id.toString()),
                "dry run did not remove custody");
        h.assertTrue(
                PartnerMail.reconcile(p, id) && !PartnerMail.reconcile(p, id),
                "single reconciliation");
        p.getEnderChestInventory().setItem(0, stack.copy());
        h.assertTrue(!FabricPartners.manage(p, id, true), "refuse duplicate");
        p.getEnderChestInventory().removeItemNoUpdate(0);
        h.assertTrue(
                FabricPartners.manage(p, id, true)
                        && FabricPartners.standard(p.getOffhandItem())
                        && !FabricLedger.get(h.getLevel()).contains(id),
                "unlink");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void locationSnapshot(GameTestHelper h) {
        var b =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            var point =
                    new Marker(
                            h.getLevel().dimension().location(),
                            java.util.UUID.randomUUID(),
                            java.util.List.of(
                                    new Marker.Target(new BlockPos(-33, 64, 128), -1),
                                    new Marker.Target(BlockPos.ZERO, 42)));
            Marker.CODEC.encode(b, point);
            h.assertTrue(
                    point.equals(Marker.CODEC.decode(b)) && !b.isReadable(),
                    "bounded locator targets");
        } finally {
            b.release();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void pinAndPress(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 2, 1);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").getBlock());
        var doll = (PlushEntity) h.getBlockEntity(pos);
        var rule =
                parse(
                                """
                {"trigger":"event","action":"press","match":"all","conditions":{"pinned":true}}
                """,
                                3)
                        .event();
        h.assertTrue(
                !rule.matches(p, false, doll) && doll.togglePin(31) && rule.matches(p, false, doll),
                "pin filter");
        var copy = new PlushEntity(doll.getBlockPos(), doll.getBlockState());
        copy.loadWithComponents(
                doll.getUpdateTag(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(
                copy.pinned() && PosePin.pinned(doll.copy()) && doll.standard(), "sync and pickup");
        h.assertTrue(!doll.togglePin(33) && !PosePin.pinned(doll.copy()), "unpin");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void viewerPrices(GameTestHelper h) throws Exception {
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        if (Boolean.getBoolean("bapp.jeiFixture")) {
            h.assertTrue(loader.isModLoaded("jei"), "missing JEI");
            h.assertTrue(dev.bapp.client.jei.JeiFeatures.SUPPORTED, "expected full JEI support");
            var plugin =
                    loader
                            .getEntrypointContainers(
                                    "jei_mod_plugin", Class.forName("mezz.jei.api.IModPlugin"))
                            .stream()
                            .filter(c -> c.getProvider().getMetadata().getId().equals(Bapp.ID))
                            .findFirst()
                            .orElseThrow()
                            .getEntrypoint();
            h.assertTrue(
                    Bapp.id("sewing_station")
                            .equals(plugin.getClass().getMethod("getPluginUid").invoke(plugin)),
                    "plugin uid");
        }
        var b =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try (var reader =
                h.getLevel()
                        .getServer()
                        .getResourceManager()
                        .openAsReader(Bapp.id("sewing.json"))) {
            var prices = new Prices(SewingCosts.read(reader));
            Prices.CODEC.encode(b, prices);
            var copy = Prices.CODEC.decode(b);
            for (String role : RoleLifecycle.designs())
                h.assertTrue(
                        copy.book().forId(role).equals(prices.book().forId(role)), "price " + role);
            Prices.CODEC.encode(b, new Prices(null));
            h.assertTrue(Prices.CODEC.decode(b).book() == null, "disable on invalid reload");
        } finally {
            b.release();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void equippedMilestones(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var wolf = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("shiroko")), true);
        var trade = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("yuuka")), true);
        p.setItemInHand(InteractionHand.MAIN_HAND, wolf);
        p.setItemInHand(InteractionHand.OFF_HAND, trade);
        Patterns.signalHands(p, "trade", "");
        Patterns.signalHands(p, "tame", "minecraft:wolf");
        var a = PartnerLife.profile(p, wolf).getCompound("memories");
        var b = PartnerLife.profile(p, trade).getCompound("memories");
        h.assertTrue(
                a.contains("wolf")
                        && !a.contains("trade")
                        && b.contains("trade")
                        && !b.contains("wolf"),
                "role gates");
        PartnerLife.milestone(p, "dragon");
        h.assertTrue(a.contains("dragon") && b.contains("dragon"), "dragon");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void creativeFrame(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.CREATIVE);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var frame =
                new net.minecraft.world.entity.decoration.ItemFrame(
                        h.getLevel(), h.absolutePos(new BlockPos(1, 2, 1)), Direction.UP);
        p.getAbilities().instabuild = true;
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        frame.interact(p, InteractionHand.MAIN_HAND);
        var hand = p.getMainHandItem();
        h.assertTrue(
                FrameGuard.partner(frame)
                        && FabricPartners.numbered(hand)
                        && PartnerLife.owned(p, hand)
                        && !FabricPartners.id(hand).equals(FabricPartners.id(frame.getItem())),
                "creative copy has fresh serial");
        stack = frame.getItem().copy();
        h.assertTrue(
                !FabricPartners.canPlace(h.getLevel(), p, stack)
                        && !FabricPartners.numbered(frame.getPickResult()),
                "duplicate or pick");
        frame.setItem(ItemStack.EMPTY);
        h.assertTrue(FabricPartners.canPlace(h.getLevel(), p, stack), "frame released");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void placedBond(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), true);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.PLUSHIES.get("hina").getBlock());
        var doll = (PlushEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        doll.store(stack);
        h.assertTrue(doll.begin(p) && doll.begin(p), "press");
        PartnerLife.second(p, stack, dev.bapp.core.Bond.Mode.HELD, 3);
        PartnerLife.second(p, stack, dev.bapp.core.Bond.Mode.HELD, 3);
        var data = new CompoundTag();
        TabletPages.partners(p, 0, data);
        var row = data.getList("rows", 10).getCompound(0);
        h.assertTrue(
                row.getLong("hug") == 1
                        && row.getLong("totalTime") == 1
                        && row.getDouble("totalMeters") == 3
                        && !row.contains("profiles")
                        && !row.getString("maker").isEmpty(),
                "shared history");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stationOffhandUpgrade(GameTestHelper h) {
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION);
        for (var mode : java.util.List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            var p = h.makeMockPlayer(mode);
            p.setPos(h.absolutePos(pos).getCenter());
            var inv = p.getInventory();
            var menu =
                    new SewingMenu(
                            6, inv, ContainerLevelAccess.create(h.getLevel(), h.absolutePos(pos)));
            p.containerMenu = menu;
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("hoshino")));
            h.assertTrue(
                    !menu.canLoadOffhand()
                            && menu.clickMenuButton(p, SewingMenu.ADOPT)
                            && menu.canLoadOffhand(),
                    "register before loading");
            var id = FabricPartners.id(p.getOffhandItem());
            menu.clicked(
                    SewingMenu.OFFHAND, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, p);
            h.assertTrue(
                    p.getOffhandItem().isEmpty()
                            && menu.eligible(menu.doll())
                            && id.equals(FabricPartners.id(menu.doll())),
                    "load registered partner");
            int buff =
                    SewingMenu.BUFF
                            + java.util.List.copyOf(PartnerBuffs.choices.keySet()).indexOf("speed");
            if (mode == GameType.SURVIVAL) {
                h.assertTrue(
                        !menu.clickMenuButton(p, buff)
                                && PartnerBuffs.choice(menu.doll()).equals("locked"),
                        "missing cost");
                inv.setItem(0, new ItemStack(Items.AMETHYST_SHARD));
                inv.setItem(1, new ItemStack(Items.STRING, 2));
            }
            h.assertTrue(
                    menu.clickMenuButton(p, buff)
                            && PartnerBuffs.choice(menu.doll()).equals("speed")
                            && inv.getItem(0).isEmpty()
                            && inv.getItem(1).isEmpty(),
                    "install speed " + mode);
            h.assertTrue(
                    menu.clickMenuButton(p, SewingMenu.DISABLE) && menu.clickMenuButton(p, buff),
                    "free reinstall");
            menu.removed(p);
            h.assertTrue(
                    inv.items.stream()
                            .anyMatch(
                                    s ->
                                            id.equals(FabricPartners.id(s))
                                                    && PartnerBuffs.choice(s).equals("speed")),
                    "return upgraded partner");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stationBatch(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION);
        p.setPos(h.absolutePos(pos).getCenter());
        Patterns.learn(p, "hina");
        var inv = p.getInventory();
        var menu =
                new SewingMenu(
                        3, inv, ContainerLevelAccess.create(h.getLevel(), h.absolutePos(pos)));
        int button = SewingMenu.batch(RoleLifecycle.designs().indexOf("hina"), 2);
        inv.setItem(0, new ItemStack(Blocks.WHITE_WOOL, 4));
        inv.setItem(1, new ItemStack(Items.STRING, 7));
        h.assertTrue(
                !menu.clickMenuButton(p, button) && inv.getItem(0).getCount() == 4, "atomic cost");
        inv.getItem(1).grow(1);
        h.assertTrue(
                !menu.clickMenuButton(p, Integer.MAX_VALUE)
                        && menu.clickMenuButton(p, button)
                        && inv.countItem(Bapp.PLUSHIES.get("hina")) == 2,
                "batch");
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        inv.setItem(3, new ItemStack(Items.STRING, 2));
        inv.setItem(4, new ItemStack(Items.AMETHYST_SHARD));
        inv.setItem(5, new ItemStack(Items.TOTEM_OF_UNDYING));
        var plan = StationService.CHARGE.plan(menu, p);
        h.assertTrue(
                plan.slot() == 37
                        && plan.error() == null
                        && !menu.quickMoveStack(p, plan.slot()).isEmpty(),
                "offhand into work slot");
        stack = menu.doll();
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.BUFF)
                        && menu.clickMenuButton(p, SewingMenu.DISABLE)
                        && menu.clickMenuButton(p, SewingMenu.CHARGE)
                        && PartnerRescue.charged(stack)
                        && inv.getItem(5).isEmpty(),
                "station upgrades");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void filtersAndChest(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos, Blocks.BARREL);
        p.setPos(h.absolutePos(pos).getCenter());
        var a = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var b = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("rio")), false);
        PartnerLife.event(p, a, "hug");
        p.setItemInHand(InteractionHand.MAIN_HAND, b);
        var data = new CompoundTag();
        data.putInt("order", 2);
        TabletPages.partners(p, 0, data);
        h.assertTrue(
                data.getList("rows", 10).getCompound(0).getUUID("id").equals(FabricPartners.id(a)),
                "bond order");
        data.putBoolean("carried", true);
        TabletPages.partners(p, 0, data);
        h.assertTrue(
                data.getList("rows", 10).size() == 1
                        && data.getList("rows", 10)
                                .getCompound(0)
                                .getUUID("id")
                                .equals(FabricPartners.id(b)),
                "carried");
        var box = (net.minecraft.world.Container) h.getLevel().getBlockEntity(h.absolutePos(pos));
        box.setItem(0, a);
        var ledger = FabricLedger.get(h.getLevel());
        h.assertTrue(
                h.absolutePos(pos)
                                .equals(
                                        PartnerLocator.container(
                                                h.getLevel(), p, ledger, FabricPartners.id(a)))
                        && PartnerLocator.container(
                                        h.getLevel(),
                                        h.makeMockPlayer(GameType.SURVIVAL),
                                        ledger,
                                        FabricPartners.id(a))
                                == null,
                "owner only container");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stationTransferPreview(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = new SewingMenu(4, p.getInventory(), ContainerLevelAccess.NULL);
        var cost = menu.price("hina");
        h.assertTrue(menu.transferIndex("hina", cost) < 0, "unlearned design");
        Patterns.learn(p, "hina");
        h.assertTrue(
                menu.transferIndex("hina", cost) == RoleLifecycle.designs().indexOf("hina")
                        && menu.transferIndex("hina", null) < 0
                        && menu.transferIndex("invalid", cost) < 0
                        && p.getInventory().isEmpty(),
                "preview validates snapshot without crafting");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void serviceRecipes(GameTestHelper h) {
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
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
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
                            && service.outputs().stream().noneMatch(FabricPartners::numbered),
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void recommendAndReload(GameTestHelper h) throws Exception {
        for (var id : RoleLifecycle.designs()) {
            var item = new ItemStack(Bapp.PLUSHIES.get(id));
            h.assertTrue(
                    PartnerBuffs.choices.containsKey(PartnerBuffs.recommendation(item)),
                    "missing recommendation " + id);
        }
        var variant = new ItemStack(Bapp.PLUSHIES.get("yuuka-motors"));
        h.assertTrue(
                "haste".equals(PartnerBuffs.recommendation(variant)), "inherit recommendation");
        var book = SewingCosts.read(new java.io.StringReader(SewingCosts.DEFAULT));
        h.assertTrue(
                SewingMenu.validated(new java.io.StringReader("{}"), book) == book
                        && SewingMenu.validated(new java.io.StringReader("{}"), null) == null,
                "retain last good, never another world");
        h.assertTrue(
                SewingMenu.validated(new java.io.StringReader(SewingCosts.DEFAULT), null)
                        .equals(book),
                "recovery");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partnerQueryAndNotice(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.TABLET));
        for (int i = 0; i < 34; i++)
            FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("rio")), false);
        var id = FabricPartners.id(stack);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        var view = TabletNetwork.start(p);
        var request =
                new TabletNetwork.Request(
                        view.token(),
                        TabletNetwork.Op.PARTNERS,
                        TabletNetwork.NONE,
                        0,
                        "",
                        "localized",
                        8 | 4);
        request.roles().set(RoleLifecycle.designs().indexOf("rio"));
        var buf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            TabletNetwork.Request.CODEC.encode(buf, request);
            var response = TabletNetwork.handle(p, TabletNetwork.Request.CODEC.decode(buf));
            var rows = response.data().getList("rows", 10);
            h.assertTrue(
                    rows.size() == 1 && id.equals(rows.getCompound(0).getUUID("id")),
                    "combined filter");
            var notice = new BondNotice("rio", 30, true);
            BondNotice.CODEC.encode(buf, notice);
            h.assertTrue(
                    notice.equals(BondNotice.CODEC.decode(buf)) && !buf.isReadable(),
                    "bounded notice payload");
        } finally {
            buf.release();
        }
        var data = new CompoundTag();
        TabletPages.partners(
                p,
                4,
                data,
                CompanionIdentity.shortId(id).toLowerCase(java.util.Locale.ROOT),
                java.util.Set.of());
        h.assertTrue(
                data.getInt("page") == 0 && data.getList("rows", 10).size() == 1,
                "search before pagination");
        PartnerLife.milestone(p, "wither");
        h.assertTrue(
                PartnerLife.profile(p, stack).getCompound("adventures").contains("wither")
                        && !FabricLedger.get(h.getLevel()).identity(id).contains("wither"),
                "private adventure");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stationCustody(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Bapp.STATION);
        p.setPos(h.absolutePos(pos).getCenter());
        var inventory = p.getInventory();
        var menu =
                new SewingMenu(
                        5,
                        inventory,
                        ContainerLevelAccess.create(h.getLevel(), h.absolutePos(pos)));
        var item = Bapp.PLUSHIES.get("hina");
        var original = FabricPartners.enroll(p, new ItemStack(item), false);
        var id = FabricPartners.id(original);
        inventory.setItem(0, original);
        inventory.setItem(1, FabricPartners.enroll(p, new ItemStack(item), false));
        h.assertTrue(
                "viewer.choose".equals(StationService.CHARGE.plan(menu, p).error()),
                "ambiguous transfer");
        inventory.setItem(1, new ItemStack(item));
        var plan = StationService.CHARGE.plan(menu, p);
        h.assertTrue(
                plan.slot() == 28 && menu.doll().isEmpty() && plan.error() == null,
                "plan never moves on hover");
        h.assertTrue(
                !menu.quickMoveStack(p, plan.slot()).isEmpty()
                        && id.equals(FabricPartners.id(menu.doll()))
                        && inventory.getItem(0).isEmpty()
                        && menu.quickMoveStack(p, 29).isEmpty(),
                "one target only");
        menu.removed(p);
        menu.removed(p);
        h.assertTrue(
                menu.doll().isEmpty()
                        && inventory.items.stream()
                                        .filter(s -> id.equals(FabricPartners.id(s)))
                                        .count()
                                == 1,
                "close returns original exactly once");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void nestedLocator(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var ledger = FabricLedger.get(h.getLevel());
        var id = FabricPartners.id(stack);
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(
                DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(
                        java.util.List.of(stack)));
        h.assertTrue(
                new PartnerLocator.Scan(ledger, id, 8, p).item(box, 0)
                        && !new PartnerLocator.Scan(ledger, id, 1, p).item(box, 0)
                        && !new PartnerLocator.Scan(ledger, id, 8, p).item(box, 3),
                "bounded nested search");
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(h.getLevel());
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
        h.assertTrue(
                "carrier".equals(new PartnerLocator.Scan(ledger, id, 8, p).entity(zombie)),
                "mob hand");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stampPermissions(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        h.assertTrue(
                !BondTester.allowed(false, false, true, true)
                        && !BondTester.allowed(true, true, false, false)
                        && BondTester.allowed(true, true, true, false)
                        && BondTester.allowed(true, true, false, true),
                "permission matrix");
        h.assertTrue(
                PartnerLife.adjustTestBond(p, stack, 100) == -1
                        && PartnerLife.profile(p, stack).getInt("bond") == 0,
                "disabled stamp never edits profile");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void boundedJournal(GameTestHelper h) {
        var ledger = new FabricLedger();
        var id = java.util.UUID.randomUUID();
        var owner = java.util.UUID.randomUUID();
        ledger.register(id, owner, "hina");
        for (int i = 0; i < 150; i++) ledger.record(id, "test");
        var data = ledger.save(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(data.getList("recentActions", 10).size() == 128, "bounded diagnostic tail");
        var restored = new FabricLedger(data);
        restored.automatic.put(owner, new java.util.LinkedHashSet<>(java.util.Set.of(id)));
        h.assertTrue(
                restored.audit(h.getLevel()).contains("inconsistent=1")
                        && restored.cleanup(false) == 1
                        && restored.cleanup(true) == 1
                        && restored.cleanup(true) == 0
                        && restored.contains(id)
                        && restored.lastAction(id).startsWith("test@"),
                "only stale index removed");
        data.remove("recentActions");
        h.assertTrue(new FabricLedger(data).contains(id), "schema 2 without optional trail");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void locatorExtension(GameTestHelper h) throws Exception {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        var ledger = FabricLedger.get(h.getLevel());
        var id = FabricPartners.id(stack);
        var pouch = new ItemStack(Items.LEATHER);
        try (var registration =
                StorageAdapters.register(
                        new StorageAdapters.Adapter() {
                            public net.minecraft.world.Container item(
                                    net.minecraft.world.entity.player.Player viewer,
                                    ItemStack item) {
                                return viewer == p && item == pouch
                                        ? new net.minecraft.world.SimpleContainer(stack)
                                        : null;
                            }
                        })) {
            h.assertTrue(
                    new PartnerLocator.Scan(ledger, id, 8, p).item(pouch, 0)
                            && !new PartnerLocator.Scan(ledger, id, 2, p).item(pouch, 0)
                            && !new PartnerLocator.Scan(
                                            ledger, id, 8, h.makeMockPlayer(GameType.SURVIVAL))
                                    .item(pouch, 0),
                    "extension respects viewer and scan budget");
        }
        h.assertTrue(
                !new PartnerLocator.Scan(ledger, id, 8, p).item(pouch, 0), "unregistered view");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void customNameAndHistory(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = FabricPartners.enroll(p, new ItemStack(Bapp.PLUSHIES.get("hina")), false);
        stack.set(
                DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Blue Moon"));
        var id = FabricPartners.id(stack);
        var record = FabricLedger.get(h.getLevel()).identity(id);
        var settings =
                java.util.List.of(
                        "bapp.detailedCompanionHistory",
                        "bapp.enableBondTools",
                        "bapp.bondToolsRequireOp");
        var previous = settings.stream().map(System::getProperty).toList();
        try {
            System.setProperty(settings.get(0), "false");
            System.setProperty(settings.get(1), "true");
            System.setProperty(settings.get(2), "false");
            p.setItemInHand(InteractionHand.OFF_HAND, stack);
            h.assertTrue(
                    PartnerLife.adjustTestBond(p, stack, 1) == dev.bapp.core.Bond.UNIT,
                    "enabled stamp");
            PartnerLife.second(p, stack, dev.bapp.core.Bond.Mode.HELD, 2);
            PartnerLife.event(p, stack, "hug");
            var data = new net.minecraft.nbt.CompoundTag();
            TabletPages.partners(p, 0, data, "blue moon", java.util.Set.of());
            var row = data.getList("rows", 10).getCompound(0);
            h.assertTrue(
                    "Blue Moon".equals(row.getString("name"))
                            && row.getLong("time") == 1
                            && !row.contains("history")
                            && record.getLong("totalTime") == 0
                            && record.getLong("hug") == 0,
                    "personal name and paused totals");
            p.getEnderChestInventory().setItem(0, stack.copy());
            h.assertTrue(
                    !FabricPartners.canPlace(h.getLevel(), p, stack),
                    "ender duplicate blocks placement");
        } finally {
            for (int i = 0; i < settings.size(); i++) {
                if (previous.get(i) == null) System.clearProperty(settings.get(i));
                else System.setProperty(settings.get(i), previous.get(i));
            }
        }
        h.succeed();
    }
}
