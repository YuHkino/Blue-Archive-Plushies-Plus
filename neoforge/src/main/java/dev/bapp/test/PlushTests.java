package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Dance;
import dev.bapp.core.FeedbackPolicy;
import dev.bapp.core.FrameBatch;
import dev.bapp.core.Press;
import dev.bapp.core.Squeeze;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class PlushTests {
    @GameTest(template = "empty")
    public static void framePlacementFacesPlayer(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var upper = new ItemFrame(level, new BlockPos(1, 2, 1), Direction.UP);
        var lower = new ItemFrame(level, new BlockPos(4, 2, 1), Direction.DOWN);
        var stack = new ItemStack(Bapp.PLUSHIES.get("hoshino").get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.moveTo(2.5, 2.5, 1.5);
        var first =
                new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(
                        player, InteractionHand.MAIN_HAND, upper);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(first);
        h.assertTrue(
                first.isCanceled()
                        && first.getCancellationResult()
                                == net.minecraft.world.InteractionResult.CONSUME,
                "vertical frame placement handled once");
        h.assertTrue(
                upper.getItem().is(Bapp.PLUSHIES.get("hoshino").get())
                        && upper.getRotation() == 6
                        && player.getMainHandItem().getCount() == 1,
                "upper frame should face east and consume one plush");
        player.moveTo(5.5, 2.5, 1.5);
        var second =
                new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(
                        player, InteractionHand.MAIN_HAND, lower);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(second);
        h.assertTrue(
                second.isCanceled()
                        && lower.getItem().is(Bapp.PLUSHIES.get("hoshino").get())
                        && lower.getRotation() == 2
                        && player.getMainHandItem().isEmpty(),
                "lower frame should face east and consume one plush");
        var centered = new ItemFrame(level, new BlockPos(7, 2, 1), Direction.UP);
        player.moveTo(7.5, 2.5, 1.5);
        player.setYRot(90);
        player.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(Bapp.PLUSHIES.get("hoshino").get()));
        var third =
                new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(
                        player, InteractionHand.MAIN_HAND, centered);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(third);
        h.assertTrue(
                third.isCanceled() && centered.getRotation() == 6,
                "centered player should use their back-facing direction");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void frameIsolation(GameTestHelper h) {
        class Probe implements FrameBatch.Batch {
            int draws, closes;

            void draw() {
                draws++;
            }

            public void close() {
                closes++;
            }
        }
        var frame = new FrameBatch<Probe>();
        Object a = new Object(), b = new Object();
        h.assertTrue(frame.acquire(a, Probe::new) == null, "queued outside world");
        frame.begin(a);
        var current = frame.acquire(a, Probe::new);
        h.assertTrue(current == frame.acquire(a, Probe::new), "split one pass");
        frame.flush(a, Probe::draw);
        frame.flush(a, Probe::draw);
        frame.end();
        h.assertTrue(current.draws == 1 && current.closes == 1, "duplicate submission");
        frame.begin(a);
        var stale = frame.acquire(a, Probe::new);
        frame.begin(b);
        h.assertTrue(!frame.pending() && stale.draws == 0 && stale.closes == 1, "abandoned frame");
        var switched = frame.acquire(b, Probe::new);
        frame.flush(a, Probe::draw);
        h.assertTrue(switched.draws == 0 && switched.closes == 1, "world switch");
        var skipped = frame.acquire(b, Probe::new);
        frame.end();
        h.assertTrue(skipped.closes == 1 && skipped.draws == 0, "skipped translucent pass");
        frame.begin(b);
        var failed = frame.acquire(b, Probe::new);
        try {
            frame.flush(
                    b,
                    ignored -> {
                        throw new IllegalStateException("draw failed");
                    });
        } catch (IllegalStateException expected) {
            h.assertTrue(!frame.pending() && failed.closes == 1, "failed draw leaked");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void voiceArbitration(GameTestHelper h) {
        var policy = new FeedbackPolicy();
        var missing = new FeedbackPolicy.Candidate("rain", true, 4, 50, java.util.List.of());
        var rain = new FeedbackPolicy.Candidate("rain", false, 1, 100, java.util.List.of("a"));
        var favorite = new FeedbackPolicy.Candidate("rain", true, 1, 100, java.util.List.of("b"));
        var danger =
                new FeedbackPolicy.Candidate(
                        "danger", false, 2, 100, java.util.List.of("b", "b", "c"));
        var rescue = new FeedbackPolicy.Candidate("rescue", false, 0, 0, java.util.List.of("save"));
        h.assertTrue(
                policy.choose(0, false, java.util.List.of(missing)).isEmpty(),
                "missing scene fallback");
        var first =
                policy.choose(0, false, java.util.List.of(missing, rain, favorite)).orElseThrow();
        h.assertTrue(first.clip().equals("b"), "preferred speaker");
        policy.started(0, first);
        h.assertTrue(
                policy.choose(23, false, java.util.List.of(danger)).isEmpty()
                        && policy.choose(24, false, java.util.List.of(rain)).isEmpty(),
                "scene and global delays");
        var second = policy.choose(24, false, java.util.List.of(danger)).orElseThrow();
        h.assertTrue(second.clip().equals("c"), "overlapping pools repeated clip");
        policy.started(24, second);
        h.assertTrue(
                policy.choose(25, true, java.util.List.of(favorite, rescue))
                                .orElseThrow()
                                .clip()
                                .equals("save")
                        && policy.choose(100, false, java.util.List.of(favorite)).isPresent()
                        && policy.choose(124, false, java.util.List.of(favorite, danger))
                                        .orElseThrow()
                                        .candidate()
                                == danger,
                "rescue interrupt and independent cooldown");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void sharedDanceSamples(GameTestHelper h) {
        var samples = new Dance.Samples();
        for (long tick = 99; tick < 145; tick++)
            for (float partial : new float[] {0, .25f, .9f}) {
                var clock = new Dance(100, 12, -1);
                var pose = samples.get(clock, tick, partial);
                h.assertTrue(pose.equals(clock.sample(tick, partial)), "clock drift");
                for (int i = 1; i < 1000; i++)
                    h.assertTrue(
                            samples.get(new Dance(100, 12, -1), tick, partial) == pose,
                            "same instant missed");
                for (int i = 0; i < 80; i++) {
                    var other = new Dance(i, 9 + i, 130);
                    h.assertTrue(
                            samples.get(other, tick, partial).equals(other.sample(tick, partial)),
                            "tail or overflow");
                }
            }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void feedback(GameTestHelper h) {
        var policy = new FeedbackPolicy();
        var pool = java.util.List.of("a", "b", "c", "d");
        String last = "";
        for (int cycle = 0; cycle < 50; cycle++) {
            var seen = new java.util.HashSet<String>();
            for (int i = 0; i < 4; i++) {
                String clip = policy.take(pool);
                h.assertTrue(!clip.equals(last) && seen.add(clip), "voice repeated");
                last = clip;
            }
        }
        policy.started(1, false);
        h.assertTrue(
                !policy.allow(2, false, false) && !policy.allow(32, true, false), "voice overlap");
        h.assertTrue(
                policy.allow(2, true, true) && policy.allow(25, false, false), "rescue priority");
        for (var density : FeedbackPolicy.Density.values()) {
            int live = 0, all = 0, reduced = 0;
            for (int i = 1; i <= 120; i++) {
                live += density.allowance(i, 1, live, 11);
                all += density.allowance(i, 1, 0, 12);
                reduced += density.allowance(i, 2, 0, 12);
                h.assertTrue(
                        density.allowance(i, 0, 0, 12) == 0 && live <= 11, "particle overflow");
            }
            h.assertTrue(
                    live == Math.min(11, all)
                            && reduced * 2 == all
                            && all
                                    == switch (density) {
                                        case LIGHT -> 10;
                                        case STANDARD -> 20;
                                        case LIVELY -> 120;
                                    },
                    "particle cadence");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rescue(GameTestHelper h) {
        for (var hand : InteractionHand.values()) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var doll = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.adopt(player, doll);
            doll.set(DataComponents.CUSTOM_NAME, Component.literal("guardian"));
            var fuel = new ItemStack(Items.TOTEM_OF_UNDYING);
            var other =
                    hand == InteractionHand.MAIN_HAND
                            ? InteractionHand.OFF_HAND
                            : InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, doll);
            player.setItemInHand(other, fuel);
            player.setShiftKeyDown(true);
            doll.use(h.getLevel(), player, hand);
            h.assertTrue(Rescue.charged(doll) && fuel.isEmpty(), "charge or fuel");
            var extra = new ItemStack(Items.TOTEM_OF_UNDYING);
            h.assertTrue(
                    !Rescue.charge(player, doll, extra) && extra.getCount() == 1, "double charge");
            var bypass =
                    new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                            player, player.damageSources().genericKill());
            Rescue.dying(bypass);
            h.assertTrue(!bypass.isCanceled() && Rescue.charged(doll), "bypass damage protected");
            player.hurt(player.damageSources().generic(), 100);
            h.assertTrue(
                    player.getHealth() == 1 && !Rescue.charged(doll) && doll.getCount() == 1,
                    "rescue or discharge");
            h.assertTrue(
                    player.getItemInHand(hand) == doll
                            && doll.getHoverName().getString().equals("guardian"),
                    "lost original");
            h.assertTrue(
                    player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)
                            && player.hasEffect(net.minecraft.world.effect.MobEffects.ABSORPTION)
                            && player.hasEffect(
                                    net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE),
                    "missing effects");
            var next =
                    new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                            player, player.damageSources().generic());
            Rescue.dying(next);
            h.assertTrue(
                    !next.isCanceled() && Rescue.charge(player, doll, extra),
                    "reuse without fuel or failed recharge");
            player.setItemInHand(hand, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.HEAD, doll);
            Rescue.dying(next);
            h.assertTrue(!next.isCanceled() && Rescue.charged(doll), "hat protected");
        }
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (var hand : InteractionHand.values()) {
            var doll = new ItemStack(Bapp.PLUSHIES.get("hoshino").get());
            Companions.adopt(player, doll);
            Rescue.charge(player, doll, new ItemStack(Items.TOTEM_OF_UNDYING));
            player.setItemInHand(hand, doll);
        }
        player.hurt(player.damageSources().generic(), 100);
        h.assertTrue(
                !Rescue.charged(player.getMainHandItem())
                        && Rescue.charged(player.getOffhandItem()),
                "double rescue");
        var mixed = h.makeMockPlayer(GameType.SURVIVAL);
        var spare = player.getOffhandItem().copy();
        mixed.setItemInHand(InteractionHand.MAIN_HAND, spare);
        mixed.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        mixed.hurt(mixed.damageSources().generic(), 100);
        h.assertTrue(
                mixed.getOffhandItem().isEmpty() && Rescue.charged(spare),
                "vanilla totem priority");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rapidUse(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (var hand : InteractionHand.values()) {
            var doll = new ItemStack(Bapp.PLUSHIES.get("shiroko").get());
            player.setItemInHand(hand, doll);
            var other =
                    hand == InteractionHand.MAIN_HAND
                            ? InteractionHand.OFF_HAND
                            : InteractionHand.MAIN_HAND;
            for (int i = 0; i < 32; i++) {
                doll.use(h.getLevel(), player, hand);
                h.assertTrue(
                        PlushItem.squeezing(player, hand) && !PlushItem.squeezing(player, other),
                        "hand isolation");
                player.releaseUsingItem();
                h.assertTrue(!PlushItem.squeezing(player, hand), "stale use");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void squeezeUse(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (var ref : Bapp.PLUSHIES.values()) {
            for (var hand : InteractionHand.values()) {
                var stack = new ItemStack(ref.get());
                player.setItemInHand(hand, stack);
                var result = stack.use(h.getLevel(), player, hand);
                h.assertTrue(
                        result.getResult().consumesAction() && player.getUseItem() == stack,
                        "use failed");
                player.releaseUsingItem();
                h.assertTrue(
                        !player.isUsingItem() && stack.getCount() == 1, "release consumed plush");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void plainPlacement(GameTestHelper h) {
        var level = h.getLevel();
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var base = h.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        var item = Bapp.PLUSHIES.get("hina").get();
        var batch = new ItemStack(item, 16);
        p.setItemInHand(InteractionHand.MAIN_HAND, batch);
        h.assertTrue(
                item.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "place");
        var doll = (PlushEntity) level.getBlockEntity(base.above());
        doll.startPress(p, level.getGameTime());
        doll.loadWithComponents(
                doll.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        var loot = Block.getDrops(level.getBlockState(base.above()), level, base.above(), doll);
        h.assertTrue(
                batch.getCount() == 15
                        && loot.size() == 1
                        && loot.getFirst().getCount() == 1
                        && ItemStack.isSameItemSameComponents(batch, loot.getFirst())
                        && DollKind.standard(batch)
                        && Companions.snapshot(p).isEmpty(),
                "changed identity, quantity or components");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void placements(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var base = h.absolutePos(new BlockPos(2, 1, 2));
        var pos = base.above();
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        h.assertTrue(Bapp.PLUSHIES.size() >= 34, "missing catalogue");
        for (var ref : Bapp.PLUSHIES.values()) {
            var item = ref.get();
            for (var support : new Block[] {Blocks.STONE, Blocks.OAK_SLAB}) {
                level.setBlockAndUpdate(base, support.defaultBlockState());
                var stack = new ItemStack(item);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("test plush"));
                Companions.adopt(player, stack);
                HeldBuffs.select(stack, HeldBuffs.recommended(stack));
                h.assertTrue(
                        Rescue.charge(player, stack, new ItemStack(Items.TOTEM_OF_UNDYING)),
                        "charge failed");
                var expected = stack.copy();
                h.assertTrue(stack.canEquip(EquipmentSlot.HEAD, player), "not wearable");
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var placed = item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                h.assertTrue(
                        placed.consumesAction() && stack.isEmpty(),
                        "placement did not consume one item");
                var state = level.getBlockState(pos);
                h.assertTrue(state.is(item.getBlock()), "wrong block");
                h.assertTrue(
                        state.getValue(PlushBlock.LOWERED) == (support == Blocks.OAK_SLAB),
                        "slab offset");
                h.assertTrue(state.getCollisionShape(level, pos).isEmpty(), "solid collision");
                var bounds = state.getShape(level, pos).bounds();
                h.assertTrue(
                        bounds.minY == (support == Blocks.OAK_SLAB ? -.5 : 0)
                                && bounds.getYsize() == 14.0 / 16,
                        "incorrect selection height or floor");
                var entity = level.getBlockEntity(pos);
                var saved = entity.saveWithFullMetadata(level.registryAccess());
                entity.loadWithComponents(saved, level.registryAccess());
                var loot = Block.getDrops(state, level, pos, entity);
                h.assertTrue(
                        loot.size() == 1 && ItemStack.matches(expected, loot.getFirst()),
                        "drop data");
                player.setShiftKeyDown(true);
                var used =
                        state.useWithoutItem(
                                level,
                                player,
                                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                h.assertTrue(used.consumesAction() && level.isEmptyBlock(pos), "pickup failed");
                h.assertTrue(player.getInventory().contains(expected), "lost pickup");
                player.getInventory().clearContent();
                player.setShiftKeyDown(false);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void nearbyMusic(GameTestHelper h) {
        var level = h.getLevel();
        var source = h.absolutePos(new BlockPos(1, 1, 1));
        var first = source.east();
        var late = first.east();
        level.setBlockAndUpdate(first.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(late.below(), Blocks.OAK_SLAB.defaultBlockState());
        var block = Bapp.PLUSHIES.get("hina").get().getBlock().defaultBlockState();
        level.setBlockAndUpdate(first, block);
        level.setBlockAndUpdate(source, Blocks.NOTE_BLOCK.defaultBlockState());
        Runnable pulse =
                () ->
                        level.gameEvent(
                                GameEvent.NOTE_BLOCK_PLAY,
                                source,
                                GameEvent.Context.of(level.getBlockState(source)));
        pulse.run();
        pulse.run();
        h.runAtTickTime(
                8,
                () -> {
                    h.assertTrue(
                            Music.at(level, first).equals(Dance.IDLE),
                            "single chord triggered dance");
                    pulse.run();
                });
        h.runAtTickTime(16, pulse);
        h.runAtTickTime(
                21,
                () -> {
                    var clock = ((PlushEntity) level.getBlockEntity(first)).clock();
                    h.assertTrue(clock.beat() == 8, "tempo not detected: " + clock);
                    h.assertTrue(
                            Music.at(level, source.east(17)).equals(Dance.IDLE), "out of range");
                    level.setBlockAndUpdate(late, block.setValue(PlushBlock.LOWERED, true));
                });
        h.runAtTickTime(
                26,
                () -> {
                    var a = (PlushEntity) level.getBlockEntity(first);
                    var b = (PlushEntity) level.getBlockEntity(late);
                    var copy = new PlushEntity(late, b.getBlockState());
                    copy.loadWithComponents(
                            b.getUpdateTag(level.registryAccess()), level.registryAccess());
                    h.assertTrue(
                            a.clock().equals(copy.clock()) && copy.clock().beat() == 8,
                            "late join clock");
                    h.assertTrue(
                            !a.saveWithFullMetadata(level.registryAccess()).contains("beat"),
                            "saved transient dance");
                });
        h.runAtTickTime(
                55,
                () -> {
                    var a = (PlushEntity) level.getBlockEntity(first);
                    h.assertTrue(
                            a.clock().sample(level.getGameTime(), 0).equals(Dance.REST),
                            "notes never stopped");
                    level.setBlockAndUpdate(source, Blocks.JUKEBOX.defaultBlockState());
                    ((JukeboxBlockEntity) level.getBlockEntity(source))
                            .setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
                });
        h.runAtTickTime(
                63,
                () -> {
                    var a = (PlushEntity) level.getBlockEntity(first);
                    var b = (PlushEntity) level.getBlockEntity(late);
                    h.assertTrue(
                            a.clock().beat() == 12 && a.clock().equals(b.clock()),
                            "jukebox start " + a.clock());
                    level.removeBlock(late, false);
                });
        h.runAtTickTime(
                79, () -> level.setBlockAndUpdate(late, block.setValue(PlushBlock.LOWERED, true)));
        h.runAtTickTime(
                84,
                () -> {
                    var a = (PlushEntity) level.getBlockEntity(first);
                    var b = (PlushEntity) level.getBlockEntity(late);
                    h.assertTrue(
                            a.clock().equals(b.clock()) && a.clock().stop() < 0, "disc late join");
                    ((JukeboxBlockEntity) level.getBlockEntity(source)).splitTheItem(1);
                });
        h.runAtTickTime(
                98,
                () -> {
                    var a = (PlushEntity) level.getBlockEntity(first);
                    h.assertTrue(
                            a.clock().sample(level.getGameTime(), 0).equals(Dance.REST),
                            "disc never stopped");
                    ((JukeboxBlockEntity) level.getBlockEntity(source))
                            .setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
                });
        h.runAtTickTime(
                106,
                () -> {
                    var box = (JukeboxBlockEntity) level.getBlockEntity(source);
                    var song =
                            JukeboxSong.fromStack(level.registryAccess(), box.getTheItem())
                                    .orElseThrow();
                    h.assertTrue(Music.at(level, first).beat() == 12, "disc replay failed");
                    box.getSongPlayer()
                            .setSongWithoutPlaying(song, song.value().lengthInTicks() - 4);
                });
        h.runAtTickTime(
                139,
                () -> {
                    var box = (JukeboxBlockEntity) level.getBlockEntity(source);
                    var a = (PlushEntity) level.getBlockEntity(first);
                    h.assertTrue(
                            !box.getTheItem().isEmpty() && !box.getSongPlayer().isPlaying(),
                            "expected finished disc");
                    h.assertTrue(
                            a.clock().sample(level.getGameTime(), 0).equals(Dance.REST),
                            "dance after song end");
                    h.succeed();
                });
    }

    @GameTest(template = "empty")
    public static void danceMath(GameTestHelper h) {
        long origin = 9000000000L;
        for (int beat = 8; beat <= 24; beat++) {
            var clock = new Dance(origin, beat, -1);
            for (int frame = 0; frame < 600; frame++) {
                var p = clock.sample(origin + frame / 4, (frame % 4) / 4f);
                h.assertTrue(p.height() >= .7299 && p.height() <= 1.1501, "bounce bounds");
                h.assertTrue(Math.abs(p.width() * p.width() * p.height() - 1) < .0001, "volume");
                for (double base : new double[] {0, -.5}) {
                    var matrix =
                            new org.joml.Matrix4f()
                                    .translate(.5f, (float) base, .5f)
                                    .rotateY((float) Math.toRadians(p.degrees()))
                                    .scale(p.width(), p.height(), p.width())
                                    .translate(-.5f, 0, -.5f);
                    h.assertTrue(
                            matrix.transformPosition(.2f, 0, .7f, new org.joml.Vector3f()).y
                                    == base,
                            "floor drift");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void holdMath(GameTestHelper h) {
        long origin = 9000000000L;
        h.assertTrue(!Press.IDLE.holding(), "idle reported holding");
        h.assertTrue(Press.IDLE.squash(origin, .5f).equals(Press.REST), "idle did not rest");

        Press held = new Press(origin, -1);
        h.assertTrue(held.holding(), "held press was not active");
        float previous = 1;
        for (int frame = 0; frame < 240; frame++) {
            double tick = origin + frame / 4 + (frame % 4) / 4.0;
            var pose = held.squash(origin + frame / 4, (frame % 4) / 4f);
            var handheld = Squeeze.sample(Squeeze.Kind.PRESS, (tick - origin) / 20, -1);
            h.assertTrue(
                    pose.height() == handheld.height(), "hold attack differs from handheld press");
            h.assertTrue(pose.height() >= .6599f && pose.height() <= 1.0001f, "hold height bounds");
            h.assertTrue(
                    pose.height() <= previous + 1e-5, "hold attack did not compress monotonically");
            h.assertTrue(
                    Math.abs(pose.width() * pose.width() * pose.height() - 1) < .0001,
                    "hold volume");
            if (frame >= 48)
                h.assertTrue(
                        Math.abs(pose.height() - .66f) < .0001f, "hold did not stay compressed");
            previous = pose.height();
        }

        Press released = held.stopping(origin + 20);
        h.assertTrue(
                !released.holding() && released.stop() == origin + 20, "release was not recorded");
        h.assertTrue(
                released.squash(origin + 20, 0).equals(held.squash(origin + 20, 0)),
                "release jumped");
        float highest = 1, lowestAfterStretch = 1;
        boolean stretched = false;
        for (int frame = 0; frame <= Press.RELEASE_TICKS * 4; frame++) {
            double tick = origin + 20 + frame / 4 + (frame % 4) / 4.0;
            var pose = released.squash(origin + 20 + frame / 4, (frame % 4) / 4f);
            var handheld = Squeeze.sample(Squeeze.Kind.PRESS, 1, (tick - origin - 20) / 20);
            h.assertTrue(pose.height() == handheld.height(), "release differs from handheld press");
            h.assertTrue(pose.height() >= .6599f && pose.height() <= 1.1301f, "release bounds");
            h.assertTrue(
                    Math.abs(pose.width() * pose.width() * pose.height() - 1) < .0001,
                    "release volume");
            highest = Math.max(highest, pose.height());
            if (pose.height() > 1.1f) stretched = true;
            if (stretched) lowestAfterStretch = Math.min(lowestAfterStretch, pose.height());
        }
        h.assertTrue(stretched && highest > 1.11f, "release did not overshoot into stretch");
        h.assertTrue(lowestAfterStretch < .97f, "release did not recoil after stretching");
        h.assertTrue(
                released.squash(origin + 20 + Press.RELEASE_TICKS, 0).equals(Press.REST),
                "release did not settle");
        Press early = held.stopping(origin + 3);
        h.assertTrue(
                early.squash(origin + 3, 0).equals(held.squash(origin + 3, 0)),
                "early release jumped");
        for (int frame = 0; frame <= Press.RELEASE_TICKS * 4; frame++) {
            double tick = origin + 3 + frame / 4 + (frame % 4) / 4.0;
            var pose = early.squash(origin + 3 + frame / 4, (frame % 4) / 4f);
            var handheld = Squeeze.sample(Squeeze.Kind.PRESS, .15, (tick - origin - 3) / 20);
            h.assertTrue(
                    pose.height() == handheld.height(),
                    "early release differs from handheld press");
        }
        h.assertTrue(
                early.squash(origin + 3 + Press.RELEASE_TICKS, 0).equals(Press.REST),
                "early release did not settle");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void placedHoldPress(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        var state = Bapp.PLUSHIES.get("hina").get().getBlock().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        long start = level.getGameTime();
        h.assertTrue(
                state.useWithoutItem(level, player, hit).consumesAction(),
                "placed chat click failed");
        var plush = (PlushEntity) level.getBlockEntity(pos);
        h.assertTrue(plush.press().equals(new Press(start, -1)), "hold clock not started");
        var squeezed = plush.press().squash(start + 12, 0);
        h.assertTrue(
                Math.abs(squeezed.height() - .66f) < .0001f && squeezed.width() > 1,
                "hold did not squash: " + squeezed);
        h.assertTrue(
                plush.press().squash(start + 200, 0).equals(squeezed),
                "hold did not stay compressed");
        h.assertTrue(
                state.useWithoutItem(level, player, hit).consumesAction(), "repeated click failed");
        h.assertTrue(
                plush.press().equals(new Press(start, -1)),
                "repeated click restarted the hold clock");
        h.assertTrue(
                !plush.startPress(player, start + 7), "another press restarted the hold clock");
        plush.stopPress(player, start + 20);
        h.assertTrue(
                plush.press().equals(new Press(start, start + 20)), "release clock not recorded");
        var middle = plush.press().squash(start + 24, 0);
        h.assertTrue(
                middle.height() > 1.11f,
                "release did not keep the handheld spring overshoot: " + middle);
        h.assertTrue(
                plush.press().squash(start + 28, 0).height() < 1f,
                "release did not recoil after the overshoot");
        h.assertTrue(
                plush.press().squash(start + 20 + Press.RELEASE_TICKS, 0).equals(Press.REST),
                "hold did not rebound to rest");

        var copy = new PlushEntity(pos, state);
        copy.loadWithComponents(plush.getUpdateTag(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy.press().equals(plush.press()), "hold clock was not synchronized");
        h.assertTrue(
                !plush.saveWithFullMetadata(level.registryAccess()).contains("holdStart"),
                "saved transient hold");
        h.assertTrue(
                plush.startPress(player, start + 50), "could not start a new hold after settling");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void motion(GameTestHelper h) {
        for (int roll = 0; roll < 4; roll++) {
            var kind = Squeeze.choose(roll);
            var held = Squeeze.sample(kind, 1, -1);
            h.assertTrue(Math.abs(held.radians()) <= .2701 && held.height() > .659, "motion limit");
            h.assertTrue(Squeeze.sample(kind, 1, 1.5).equals(Squeeze.REST), "did not settle");
            for (int frame = 0; frame < 90; frame++) {
                var pose = Squeeze.sample(kind, 1, frame / 60.0);
                var bend = Squeeze.Bend.of(pose.radians());
                h.assertTrue(bend.x(.4f, 0) == .4f && bend.y(.4f, 0) == 0, "anchor moved");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void heldBuffs(GameTestHelper h) {
        for (String id : Bapp.PLUSHIES.keySet()) {
            h.assertTrue(HeldBuffs.forDoll(id) != null, "missing held buff for " + id);
        }
        for (String[] pair :
                new String[][] {
                    {"hoshino", "hoshino-wandering"},
                    {"hoshino", "hoshino-classic"},
                    {"mutsuki", "mutsuki-ii"},
                    {"yuuka", "yuuka-motors"},
                    {"koyuki", "koyuki-ice"},
                    {"ayane", "ayane-ii"},
                    {"aru", "aru-shocked"}
                }) {
            h.assertTrue(
                    HeldBuffs.forDoll(pair[0]).equals(HeldBuffs.forDoll(pair[1])),
                    "variant does not inherit its base buff: " + pair[1]);
        }

        var hoshino = new ItemStack(Bapp.PLUSHIES.get("hoshino").get());
        var shiroko = new ItemStack(Bapp.PLUSHIES.get("shiroko").get());
        var buffed = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(
                HeldBuffs.forStack(hoshino) == null && !HeldBuffs.unlocked(hoshino),
                "new plush has buff");
        Companions.adopt(buffed, hoshino);
        Companions.adopt(buffed, shiroko);
        HeldBuffs.select(hoshino, HeldBuffs.recommended(hoshino));
        HeldBuffs.select(shiroko, HeldBuffs.recommended(shiroko));
        buffed.setItemInHand(InteractionHand.MAIN_HAND, hoshino);
        buffed.setItemInHand(InteractionHand.OFF_HAND, shiroko);
        HeldBuffs.tick(new PlayerTickEvent.Post(buffed));
        var resistance = HeldBuffs.forDoll("hoshino");
        var speed = HeldBuffs.forDoll("shiroko");
        h.assertTrue(
                !resistance.effect().equals(speed.effect()),
                "test dolls should give distinct effects");
        var mainEffect = buffed.getEffect(resistance.effect());
        var offEffect = buffed.getEffect(speed.effect());
        h.assertTrue(
                mainEffect != null
                        && mainEffect.getAmplifier() == resistance.amplifier()
                        && mainEffect.getDuration() == HeldBuffs.DURATION,
                "main hand buff missing");
        h.assertTrue(offEffect == null, "off hand stacked");
        buffed.setItemInHand(
                InteractionHand.MAIN_HAND, new ItemStack(Bapp.PLUSHIES.get("hina").get()));
        HeldBuffs.apply(buffed);
        h.assertTrue(
                !buffed.hasEffect(resistance.effect()) && buffed.hasEffect(speed.effect()),
                "off hand fallback");
        buffed.addEffect(new MobEffectInstance(speed.effect(), 600, 1));
        buffed.setItemInHand(InteractionHand.MAIN_HAND, hoshino);
        HeldBuffs.apply(buffed);
        h.assertTrue(
                buffed.hasEffect(speed.effect())
                        && buffed.getEffect(speed.effect()).getAmplifier() == 1,
                "external effect removed");
        h.assertTrue(HeldBuffs.DURATION > 200, "held buffs would enter Night Vision's fade window");

        var ayane = new ItemStack(Bapp.PLUSHIES.get("ayane").get());
        var scout = h.makeMockPlayer(GameType.SURVIVAL);
        Companions.adopt(scout, ayane);
        HeldBuffs.select(ayane, HeldBuffs.recommended(ayane));
        scout.setItemInHand(InteractionHand.MAIN_HAND, ayane);
        HeldBuffs.apply(scout);
        HeldBuffs.apply(scout);
        var nightVision = scout.getEffect(MobEffects.NIGHT_VISION);
        h.assertTrue(
                nightVision != null && !nightVision.endsWithin(200),
                "Night Vision would flicker while its doll is held");

        var stronger = h.makeMockPlayer(GameType.SURVIVAL);
        stronger.addEffect(
                new MobEffectInstance(resistance.effect(), 1200, resistance.amplifier() + 1));
        stronger.setItemInHand(InteractionHand.MAIN_HAND, hoshino);
        HeldBuffs.apply(stronger);
        var strongerEffect = stronger.getEffect(resistance.effect());
        h.assertTrue(
                strongerEffect != null
                        && strongerEffect.getAmplifier() == resistance.amplifier() + 1
                        && strongerEffect.getDuration() == 1200,
                "a stronger potion was weakened");

        var lasting = h.makeMockPlayer(GameType.SURVIVAL);
        lasting.addEffect(new MobEffectInstance(resistance.effect(), 1200, resistance.amplifier()));
        lasting.setItemInHand(InteractionHand.MAIN_HAND, hoshino);
        lasting.setItemInHand(InteractionHand.OFF_HAND, hoshino.copy());
        HeldBuffs.apply(lasting);
        var lastingEffect = lasting.getEffect(resistance.effect());
        h.assertTrue(
                lastingEffect != null
                        && lastingEffect.getAmplifier() == resistance.amplifier()
                        && lastingEffect.getDuration() == 1200,
                "two equal buffs stacked, refreshed or cut a potion");

        var shortPotion = h.makeMockPlayer(GameType.SURVIVAL);
        shortPotion.addEffect(
                new MobEffectInstance(resistance.effect(), 20, resistance.amplifier()));
        shortPotion.setItemInHand(InteractionHand.MAIN_HAND, hoshino);
        HeldBuffs.apply(shortPotion);
        var toppedUp = shortPotion.getEffect(resistance.effect());
        h.assertTrue(
                toppedUp != null && toppedUp.getDuration() == 20,
                "short potion should remain independent");

        lasting.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        lasting.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        HeldBuffs.apply(lasting);
        h.assertTrue(
                lasting.getEffect(resistance.effect()) != null,
                "removing the doll cleared the effect immediately");

        var worn = h.makeMockPlayer(GameType.SURVIVAL);
        worn.setItemSlot(EquipmentSlot.HEAD, hoshino.copy());
        worn.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
        HeldBuffs.apply(worn);
        var wornEffect = worn.getEffect(resistance.effect());
        h.assertTrue(
                wornEffect != null
                        && wornEffect.getAmplifier() == resistance.amplifier()
                        && wornEffect.getDuration() == HeldBuffs.DURATION,
                "worn plush did not grant its buff");

        boolean tools = CompanionEvents.DEBUG_BOND.get(), op = CompanionEvents.DEBUG_OP.get();
        try {
            CompanionEvents.DEBUG_BOND.set(true);
            CompanionEvents.DEBUG_OP.set(false);
            var growing = h.makeMockPlayer(GameType.SURVIVAL);
            var growingDoll = new ItemStack(Bapp.PLUSHIES.get("hoshino").get());
            Companions.adopt(growing, growingDoll);
            HeldBuffs.select(growingDoll, HeldBuffs.recommended(growingDoll));
            growing.setItemInHand(InteractionHand.OFF_HAND, growingDoll);
            for (int i = 0; i < 4; i++) {
                growing.setShiftKeyDown(true);
                var tester = new ItemStack(Bapp.BOND_PLUS.get());
                growing.setItemInHand(InteractionHand.MAIN_HAND, tester);
                tester.use(growing.level(), growing, InteractionHand.MAIN_HAND);
            }
            growing.setShiftKeyDown(false);
            growing.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            growing.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            growing.setItemSlot(EquipmentSlot.HEAD, growingDoll);
            HeldBuffs.apply(growing);
            var grown = growing.getEffect(resistance.effect());
            h.assertTrue(
                    grown != null
                            && grown.getAmplifier() == 1
                            && HeldBuffs.amplifier(resistance, 3) == 1,
                    "bond level did not grow a head buff");
        } finally {
            CompanionEvents.DEBUG_BOND.set(tools);
            CompanionEvents.DEBUG_OP.set(op);
        }
        h.succeed();
    }
}
