package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Dance;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class SewingTests {
    @GameTest(template = "empty")
    public static void protectedIngredients(GameTestHelper h) throws Exception {
        var cost =
                new SewingCosts.Cost(
                        new SewingCosts.Need(List.of(Items.SHULKER_BOX), 1),
                        new SewingCosts.Need(List.of(Items.STRING), 1));
        var full = new ItemStack(Items.SHULKER_BOX);
        full.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        var empty = new ItemStack(Items.SHULKER_BOX);
        var thread = new ItemStack(Items.STRING, 2);
        var slots = List.of(full, empty, thread);
        h.assertTrue(
                !cost.pay(slots, false, 2)
                        && !cost.pay(slots, true, 2)
                        && !empty.isEmpty()
                        && thread.getCount() == 2,
                "partial batch charged");
        try (var ignored =
                StorageAdapters.register(
                        new StorageAdapters.Adapter() {
                            @Override
                            public IItemHandler item(ItemStack item) {
                                if (item == empty) {
                                    throw new IllegalStateException("unreadable");
                                }
                                return null;
                            }
                        })) {
            h.assertTrue(
                    cost.allocate(slots) == null && !cost.pay(slots, true),
                    "unknown storage consumed");
        }
        h.assertTrue(
                cost.pay(slots, true)
                        && empty.isEmpty()
                        && !full.isEmpty()
                        && thread.getCount() == 1,
                "wrong container charged");
        h.succeed();
    }

    private static SewingMenu open(GameTestHelper h, Player player) {
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        var level = h.getLevel();
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        level.setBlockAndUpdate(pos, Bapp.STATION.get().defaultBlockState());
        return new SewingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, pos));
    }

    @GameTest(template = "empty")
    public static void viewerCatalogue(GameTestHelper h) {
        boolean loaded = ModList.get().isLoaded("jei");
        h.assertTrue(
                loaded == Boolean.getBoolean("bapp.testWithJei"), "unexpected JEI environment");
        var mods = ModList.get();
        var range =
                mods
                        .getModContainerById(Bapp.ID)
                        .orElseThrow()
                        .getModInfo()
                        .getDependencies()
                        .stream()
                        .filter(dep -> dep.getModId().equals("jei"))
                        .findFirst()
                        .orElseThrow()
                        .getVersionRange();
        for (String version :
                java.util.List.of("19.8.4.110", "19.22.0.315", "19.76.1.484", "20.0.0")) {
            h.assertTrue(
                    range.containsVersion(
                            new org.apache.maven.artifact.versioning.DefaultArtifactVersion(
                                    version)),
                    "optional JEI rejected by metadata " + version);
        }
        if (loaded) {
            JeiProbe.check(h);
        }
        var ids = new HashSet<ResourceLocation>();
        for (var kind : SewingRecipes.Kind.values()) {
            var entries = kind.entries();
            int expected =
                    switch (kind) {
                        case SEW -> Bapp.PLUSHIES.size();
                        case UPGRADE -> HeldBuffs.choices().size();
                        case CHARGE -> 1;
                    };
            h.assertTrue(
                    entries.size() == expected && !kind.materials().isEmpty(),
                    "catalogue count " + kind);
            for (var entry : entries) {
                h.assertTrue(ids.add(entry.id()), "duplicate viewer id");
                var outputs = entry.outputs();
                if (kind == SewingRecipes.Kind.SEW) {
                    var base =
                            VariantUnlocks.special(entry.design())
                                    ? HeldBuffs.student(entry.design())
                                    : null;
                    h.assertTrue(
                            entry.unlockHint()
                                    .is(
                                            base == null
                                                    ? Bapp.PATTERN.get()
                                                    : Bapp.PLUSHIES.get(base).get()),
                            "unlock");
                    h.assertTrue(
                            outputs.size() == 1
                                    && outputs.getFirst()
                                            .is(Bapp.PLUSHIES.get(entry.design()).get()),
                            "design");
                    continue;
                }
                var inputs = entry.inputs();
                h.assertTrue(
                        inputs.size() == Bapp.PLUSHIES.size() && inputs.size() == outputs.size(),
                        "linked slots");
                for (int i = 0; i < inputs.size(); i++) {
                    var in = inputs.get(i);
                    var out = outputs.get(i);
                    h.assertTrue(
                            out.is(in.getItem()) && !Rescue.charged(in) && !HeldBuffs.unlocked(in),
                            "input changed");
                    h.assertTrue(
                            Rescue.charged(out) == (kind == SewingRecipes.Kind.CHARGE)
                                    && Objects.equals(HeldBuffs.forStack(out), entry.buff()),
                            "preview lost state");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void viewerTransfer(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = open(h, p);
        var make = SewingRecipes.Kind.SEW.entries(menu.priceBook()).getLast();
        var beforeSync = SewingRecipes.Kind.SEW.entries().getLast();
        if (!make.cost().equals(beforeSync.cost())) {
            h.assertTrue(
                    "stale".equals(beforeSync.plan(menu).error()), "old viewer price accepted");
        }
        var upgrade = SewingRecipes.Kind.UPGRADE.entries().getLast();
        var charge = SewingRecipes.Kind.CHARGE.entries().getFirst();
        h.assertTrue(make.plan(menu).design() == menu.designs.size() - 1, "page two");
        h.assertTrue("insert".equals(charge.plan(menu).error()), "missing plush");
        var doll = make.outputs().getFirst();
        Companions.adopt(p, doll);
        menu.getSlot(1).set(doll);
        menu.getSlot(2).set(doll.copy());
        h.assertTrue("choose".equals(upgrade.plan(menu).error()), "ambiguous inventory");
        menu.getSlot(2).set(ItemStack.EMPTY);
        var plan = upgrade.plan(menu);
        h.assertTrue(
                plan.moveSlot() == 1
                        && plan.effect() == menu.effects.size() - 1
                        && menu.doll().isEmpty(),
                "dry run");
        menu.quickMoveStack(p, plan.moveSlot());
        menu.preview(plan);
        h.assertTrue(
                menu.takePreview() == plan && menu.takePreview() == null, "preview consumed once");
        h.assertTrue(
                "clear".equals(make.plan(menu).error()) && charge.plan(menu).moveSlot() == -1,
                "occupied");
        h.assertTrue(
                !Rescue.charged(menu.doll()) && !HeldBuffs.unlocked(menu.doll()),
                "transfer spent items");
        menu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue("cursor".equals(upgrade.plan(menu).error()), "cursor");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void stationSupport(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.OAK_SLAB.defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bapp.MACHINE.get()));
        var hit = new BlockHitResult(pos.getCenter(), Direction.UP, pos.below(), false);
        var ctx =
                new BlockPlaceContext(
                        player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit);
        var low = Bapp.STATION.get().getStateForPlacement(ctx);
        h.assertTrue(low.getValue(SewingStation.LOWERED), "slab placement");
        for (var facing : Direction.Plane.HORIZONTAL) {
            var s = low.setValue(SewingStation.FACING, facing);
            h.assertTrue(
                    s.getShape(level, pos).min(Direction.Axis.Y) == -.5
                            && s.getCollisionShape(level, pos).min(Direction.Axis.Y) == -.5,
                    "station floats");
        }
        level.setBlockAndUpdate(pos, low);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!level.getBlockState(pos).getValue(SewingStation.LOWERED), "buried station");
        level.removeBlock(pos.below(), false);
        h.assertTrue(level.isEmptyBlock(pos), "unsupported station");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pinDance(GameTestHelper h) {
        var level = h.getLevel();
        var regs = level.registryAccess();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var pin = new ItemStack(Bapp.PIN.get());
        var grid =
                CraftingInput.of(
                        2,
                        1,
                        List.of(
                                new ItemStack(Items.LAPIS_LAZULI),
                                new ItemStack(Items.IRON_NUGGET)));
        h.assertTrue(
                level.getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, grid, level)
                        .orElseThrow()
                        .value()
                        .assemble(grid, regs)
                        .is(Bapp.PIN.get()),
                "pin recipe");
        player.setItemInHand(hand, pin);
        var item = Bapp.PLUSHIES.get("shiroko").get();
        var state = item.getBlock().defaultBlockState().setValue(PlushBlock.ROTATION, 3);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        var plush = (PlushEntity) level.getBlockEntity(pos);
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("test"));
        Companions.adopt(player, stack);
        Rescue.charge(player, stack, new ItemStack(Items.TOTEM_OF_UNDYING));
        state.getBlock().setPlacedBy(level, pos, state, player, stack);
        var tag = plush.getUpdateTag(regs);
        long now = level.getGameTime();
        tag.putLong("start", now - 18);
        tag.putInt("beat", 12);
        plush.loadWithComponents(tag, regs);
        float yaw = plush.yaw(plush.clock().sample(now, 0).degrees());
        var hit = new BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
        var ctx = new UseOnContext(player, hand, hit);
        h.assertTrue(
                pin.getItem().useOn(ctx).consumesAction() && plush.pinned() && pin.getCount() == 1,
                "pin interaction");
        h.assertTrue(
                plush.yaw(300) == yaw
                        && plush.dancePose(now, 0).height() < 1
                        && plush.dancePose(now + 6, 0).equals(Dance.REST),
                "freeze yaw and relax");
        var client = new PlushEntity(pos, state);
        client.loadWithComponents(plush.getUpdateTag(regs), regs);
        h.assertTrue(client.pinned() && client.yaw(0) == yaw, "late observer");
        var saved = plush.saveWithFullMetadata(regs);
        var restored = new PlushEntity(pos, state);
        restored.loadWithComponents(saved, regs);
        h.assertTrue(restored.pinned() && restored.yaw(10) == yaw, "pin reload");
        player.setItemInHand(hand, ItemStack.EMPTY);
        h.assertTrue(
                plush.startPress(player, now + 7) && plush.press().squash(now + 22, 0).height() < 1,
                "locked squeeze");
        plush.stopPress(player, now + 23);
        var drops = Block.getDrops(state, level, pos, plush);
        var held = drops.getFirst();
        h.assertTrue(
                PosePin.pinned(held)
                        && Rescue.charged(held)
                        && held.getHoverName().getString().equals("test"),
                "pickup");
        player.setItemInHand(hand, pin);
        pin.getItem().useOn(ctx);
        h.assertTrue(
                !plush.pinned()
                        && plush.dancePose(now + 9, 0).equals(plush.clock().sample(now + 9, 0)),
                "rejoin");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void recipes(GameTestHelper h) {
        var level = h.getLevel();
        var iron = new ItemStack(Items.IRON_INGOT);
        var wood = new ItemStack(Items.OAK_PLANKS);
        var grid =
                CraftingInput.of(
                        3,
                        3,
                        List.of(
                                iron,
                                ItemStack.EMPTY,
                                ItemStack.EMPTY,
                                iron,
                                ItemStack.EMPTY,
                                new ItemStack(Items.REDSTONE),
                                wood,
                                wood,
                                wood));
        var paper =
                CraftingInput.of(
                        2, 1, List.of(new ItemStack(Items.STRING), new ItemStack(Items.PAPER)));
        for (var recipe : List.of(grid, paper)) {
            var found =
                    level.getRecipeManager()
                            .getRecipeFor(RecipeType.CRAFTING, recipe, level)
                            .orElseThrow();
            h.assertTrue(
                    found.value()
                            .assemble(recipe, level.registryAccess())
                            .is(recipe == grid ? Bapp.MACHINE.get() : Bapp.PATTERN.get()),
                    "recipe output");
        }
        var station = Bapp.STATION.get().defaultBlockState();
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, station);
        var drops = Block.getDrops(station, level, pos, null);
        h.assertTrue(drops.size() == 1 && drops.getFirst().is(Bapp.MACHINE.get()), "station loot");
        for (var facing : Direction.Plane.HORIZONTAL) {
            h.assertTrue(
                    !station.setValue(SewingStation.FACING, facing).getShape(level, pos).isEmpty(),
                    "missing shape");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void patterns(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var inv = p.getInventory();
        var menu = open(h, p);
        int first = menu.designs.indexOf("koyuki"), next = menu.designs.indexOf("shiroko");
        int ice = menu.designs.indexOf("koyuki-ice");
        h.assertTrue(!menu.clickMenuButton(p, SewingMenu.LEARN + ice), "variant bypass");
        h.assertTrue(!menu.clickMenuButton(p, SewingMenu.PARTNER + first), "missing pattern");
        h.assertTrue(!menu.clickMenuButton(p, SewingMenu.LEARN + first), "no free first pattern");
        inv.setItem(0, new ItemStack(Bapp.PATTERN.get()));
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.LEARN + first) && inv.getItem(0).isEmpty(),
                "first pattern cost");
        h.assertTrue(!menu.clickMenuButton(p, SewingMenu.LEARN + next), "second free pattern");
        inv.setItem(0, new ItemStack(Bapp.PATTERN.get(), 2));
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.LEARN + next) && inv.getItem(0).getCount() == 1,
                "paper cost");
        h.assertTrue(
                !menu.clickMenuButton(p, SewingMenu.LEARN + next) && inv.getItem(0).getCount() == 1,
                "duplicate spend");
        inv.setItem(1, new ItemStack(Items.WHITE_WOOL));
        inv.setItem(2, new ItemStack(Items.STRING, 4));
        h.assertTrue(
                !menu.clickMenuButton(p, SewingMenu.PARTNER + first)
                        && inv.getItem(2).getCount() == 4
                        && inv.getItem(1).getCount() == 1,
                "partial spend");
        inv.setItem(3, new ItemStack(Items.PINK_WOOL));
        h.assertTrue(menu.clickMenuButton(p, SewingMenu.PARTNER + first), "craft failed");
        h.assertTrue(
                Patterns.collected(p, "koyuki")
                        && !Patterns.collected(p, "shiroko")
                        && Patterns.known(p, "koyuki")
                        && Patterns.known(p, "shiroko")
                        && !Patterns.known(p, "koyuki-ice"),
                "crafted plush changed the wrong pattern state");
        h.assertTrue(
                menu.doll().is(Bapp.PLUSHIES.get("koyuki").get())
                        && !HeldBuffs.unlocked(menu.doll())
                        && !Rescue.charged(menu.doll())
                        && inv.getItem(2).isEmpty()
                        && inv.getItem(3).isEmpty(),
                "craft state");
        h.assertTrue(!menu.clickMenuButton(p, SewingMenu.MAKE + next), "overwrote work slot");
        h.assertTrue(
                Companions.snapshot(p).size() == 1,
                "sewing did not create the maker's personal archive");
        h.assertTrue(
                !Companions.adopt(p, menu.doll())
                        && Patterns.collected(p, "koyuki")
                        && !Patterns.collected(p, "shiroko"),
                "a sewn plush could be enrolled twice or changed another pattern");
        var made = menu.doll().copy();
        var details = Companions.snapshot(p).getFirst().getCompound("total");
        h.assertTrue(
                Companions.id(made) != null
                        && details.getString("maker").equals(p.getGameProfile().getName())
                        && !details.getString("date").isBlank(),
                "missing provenance");
        menu.removed(p);
        h.assertTrue(menu.doll().isEmpty() && inv.contains(made), "return original doll");
        var second = open(h, p);
        h.assertTrue(
                second.known(first) && second.known(next) && !second.known(ice),
                "permanent pattern");
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(
                !second.clickMenuButton(other, SewingMenu.LEARN + first)
                        && !open(h, other).known(first),
                "other player");
        p.setPos(p.getX() + 100, p.getY(), p.getZ());
        h.assertTrue(
                !second.clickMenuButton(p, SewingMenu.LEARN + menu.designs.indexOf("hina")),
                "range");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void upgrade(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var inv = p.getInventory();
        var menu = open(h, p);
        var doll = new ItemStack(Bapp.PLUSHIES.get("hoshino").get());
        doll.set(DataComponents.CUSTOM_NAME, Component.literal("test"));
        Companions.adopt(p, doll);
        inv.setItem(0, doll);
        h.assertTrue(
                !menu.quickMoveStack(p, 28).isEmpty() && !menu.doll().isEmpty(), "shift insert");
        inv.setItem(1, new ItemStack(Items.TOTEM_OF_UNDYING));
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.CHARGE)
                        && inv.getItem(1).isEmpty()
                        && !HeldBuffs.unlocked(menu.doll()),
                "totem only");
        inv.setItem(1, new ItemStack(Items.TOTEM_OF_UNDYING));
        h.assertTrue(
                !menu.clickMenuButton(p, SewingMenu.CHARGE) && inv.getItem(1).getCount() == 1,
                "double charge");
        inv.setItem(2, new ItemStack(Items.AMETHYST_SHARD, 2));
        h.assertTrue(
                !menu.clickMenuButton(p, SewingMenu.INSTALL) && inv.getItem(2).getCount() == 2,
                "partial unlock");
        inv.setItem(3, new ItemStack(Items.STRING, 3));
        h.assertTrue(
                !menu.clickMenuButton(p, Integer.MAX_VALUE) && !menu.clickMenuButton(p, -1),
                "invalid action");
        for (int i = 0; i < menu.effects.size(); i++) {
            h.assertTrue(menu.clickMenuButton(p, SewingMenu.INSTALL + i), "install " + i);
            h.assertTrue(
                    menu.effects.get(i).equals(HeldBuffs.forStack(menu.doll()))
                            && Rescue.charged(menu.doll()),
                    "wrong effect");
        }
        h.assertTrue(
                inv.getItem(2).getCount() == 1 && inv.getItem(3).getCount() == 1, "non-free swap");
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.DISABLE)
                        && HeldBuffs.unlocked(menu.doll())
                        && HeldBuffs.forStack(menu.doll()) == null
                        && Rescue.charged(menu.doll()),
                "disable");
        var regs = h.getLevel().registryAccess();
        var copy = ItemStack.parse(regs, menu.doll().save(regs)).orElseThrow();
        h.assertTrue(
                HeldBuffs.unlocked(copy)
                        && HeldBuffs.forStack(copy) == null
                        && Rescue.charged(copy),
                "disabled reload");
        menu.getSlot(0).set(copy);
        int speed = menu.effects.indexOf(HeldBuffs.forDoll("shiroko"));
        h.assertTrue(
                menu.clickMenuButton(p, SewingMenu.INSTALL + speed)
                        && inv.getItem(2).getCount() == 1,
                "reactivate");
        menu.removed(p);
        h.assertTrue(p.getMainHandItem().getHoverName().getString().equals("test"), "name lost");
        p.hurt(p.damageSources().generic(), 100);
        h.assertTrue(
                p.getHealth() == 1
                        && !Rescue.charged(p.getMainHandItem())
                        && menu.effects.get(speed).equals(HeldBuffs.forStack(p.getMainHandItem())),
                "rescue consumed buff");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void variantEvent(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        for (var base : new HashSet<>(HeldBuffs.variants().values())) {
            level.setBlockAndUpdate(
                    pos, Bapp.PLUSHIES.get(base).get().getBlock().defaultBlockState());
            var entity = (PlushEntity) level.getBlockEntity(pos);
            entity.startPress(player, 10);
            h.assertTrue(!Patterns.known(player, "hoshino-wandering"), "silent unlock");
            entity.stopPress(player, 11);
            var playing = new CompoundTag();
            playing.putLong("start", 1);
            playing.putInt("beat", 12);
            playing.putLong("stop", -1);
            entity.loadWithComponents(playing, level.registryAccess());
            entity.startPress(player, 15);
            if (base.equals("hoshino")) {
                h.assertTrue(Patterns.known(player, "hoshino-classic"), "dance unlock");
            }
            level.removeBlock(pos, false);
        }
        h.assertTrue(
                Patterns.known(player, "hoshino-classic")
                        && !Patterns.known(player, "hoshino-wandering"),
                "separate patterns");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void independentSlots(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = open(h, player);
        var inv = player.getInventory();
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.adopt(player, stack);
        menu.getSlot(0).set(stack);
        inv.setItem(0, new ItemStack(Items.AMETHYST_SHARD));
        inv.setItem(1, new ItemStack(Items.STRING));
        h.assertTrue(
                !menu.canPay(SewingMenu.INSTALL)
                        && !menu.clickMenuButton(player, SewingMenu.INSTALL)
                        && menu.materialCount(Items.AMETHYST_SHARD) == 1
                        && !HeldBuffs.unlocked(stack),
                "one string bypass");
        inv.setItem(4, new ItemStack(Items.STRING));
        inv.setItem(0, ItemStack.EMPTY);
        h.assertTrue(
                !menu.canPay(SewingMenu.INSTALL)
                        && !menu.clickMenuButton(player, SewingMenu.INSTALL)
                        && menu.materialCount(Items.STRING) == 2,
                "shard missing");
        inv.setItem(0, new ItemStack(Items.AMETHYST_SHARD));
        h.assertTrue(
                menu.canPay(SewingMenu.INSTALL)
                        && menu.clickMenuButton(player, SewingMenu.INSTALL)
                        && !Rescue.charged(stack),
                "buff required charge");
        h.assertTrue(
                menu.materialCount(Items.AMETHYST_SHARD) == 0
                        && menu.materialCount(Items.STRING) == 0,
                "exact cost");
        var chosen = HeldBuffs.forStack(stack);
        h.assertTrue(
                chosen != null && !menu.clickMenuButton(player, SewingMenu.CHARGE),
                "missing totem bypass");
        inv.setItem(0, new ItemStack(Items.TOTEM_OF_UNDYING));
        h.assertTrue(
                menu.clickMenuButton(player, SewingMenu.CHARGE)
                        && chosen.equals(HeldBuffs.forStack(stack)),
                "charge overwrote buff");
        h.assertTrue(
                !menu.quickMoveStack(player, 0).isEmpty() && menu.doll().isEmpty(), "shift return");
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().removeBlock(pos, false);
        h.assertTrue(
                !menu.stillValid(player) && !menu.clickMenuButton(player, SewingMenu.LEARN),
                "destroyed station");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void missingComponents(GameTestHelper h) {
        var regs = h.getLevel().registryAccess();
        for (var entry : Bapp.PLUSHIES.entrySet()) {
            com.mojang.logging.LogUtils.getLogger().info("BAPP_CONTENT_ROLE {}", entry.getKey());
            var fresh = new ItemStack(entry.getValue().get());
            CompoundTag saved = (CompoundTag) fresh.save(regs);
            h.assertTrue(
                    !HeldBuffs.unlocked(ItemStack.parse(regs, saved).orElseThrow()),
                    "new stack migrated");
            saved.remove("components");
            var migrated = ItemStack.parse(regs, saved).orElseThrow();
            h.assertTrue(!HeldBuffs.unlocked(migrated), "missing data granted an upgrade");
        }
        h.succeed();
    }
}
