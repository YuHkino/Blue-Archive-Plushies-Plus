package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Squeeze;
import dev.bapp.core.Dance;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class PlushTests {
    @GameTest(template = "empty")
    public static void squeezeUse(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (var ref : Bapp.PLUSHIES.values()) {
            for (var hand : InteractionHand.values()) {
                var stack = new ItemStack(ref.get());
                player.setItemInHand(hand, stack);
                var result = stack.use(h.getLevel(), player, hand);
                h.assertTrue(result.getResult().consumesAction() && player.getUseItem() == stack, "use failed");
                player.releaseUsingItem();
                h.assertTrue(!player.isUsingItem() && stack.getCount() == 1, "release consumed plush");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void placements(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var base = h.absolutePos(new BlockPos(2,1,2));
        var pos = base.above();
        var hit = new BlockHitResult(Vec3.atCenterOf(base),Direction.UP,base,false);
        h.assertTrue(Bapp.PLUSHIES.size() >= 34, "missing catalogue");
        for (var ref : Bapp.PLUSHIES.values()) {
            var item = ref.get();
            for (var support : new Block[]{Blocks.STONE,Blocks.OAK_SLAB}) {
                level.setBlockAndUpdate(base,support.defaultBlockState());
                var stack = new ItemStack(item);
                stack.set(DataComponents.CUSTOM_NAME,Component.literal("test plush"));
                var expected = stack.copy();
                h.assertTrue(stack.canEquip(EquipmentSlot.HEAD,player), "not wearable");
                player.setItemInHand(InteractionHand.MAIN_HAND,stack);
                var placed = item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
                h.assertTrue(placed.consumesAction() && stack.isEmpty(), "placement did not consume one item");
                var state = level.getBlockState(pos);
                h.assertTrue(state.is(item.getBlock()), "wrong block");
                h.assertTrue(state.getValue(PlushBlock.LOWERED)==(support==Blocks.OAK_SLAB), "slab offset");
                h.assertTrue(state.getCollisionShape(level,pos).isEmpty(), "solid collision");
                var bounds = state.getShape(level,pos).bounds();
                h.assertTrue(bounds.minY == (support == Blocks.OAK_SLAB ? -.5 : 0)
                        && bounds.getYsize() == 14.0 / 16, "incorrect selection height or floor");
                var entity = level.getBlockEntity(pos);
                var saved = entity.saveWithFullMetadata(level.registryAccess());
                entity.loadWithComponents(saved,level.registryAccess());
                var loot = Block.getDrops(state,level,pos,entity);
                h.assertTrue(loot.size()==1 && ItemStack.matches(expected,loot.getFirst()), "drop data");
                player.setShiftKeyDown(true);
                var used = state.useWithoutItem(level,player,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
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
        var source = h.absolutePos(new BlockPos(1,1,1));
        var first = source.east();
        var late = first.east();
        level.setBlockAndUpdate(first.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(late.below(), Blocks.OAK_SLAB.defaultBlockState());
        var block = Bapp.PLUSHIES.get("hina").get().getBlock().defaultBlockState();
        level.setBlockAndUpdate(first, block);
        level.setBlockAndUpdate(source, Blocks.NOTE_BLOCK.defaultBlockState());
        Runnable pulse = () -> level.gameEvent(GameEvent.NOTE_BLOCK_PLAY,source,
                GameEvent.Context.of(level.getBlockState(source)));
        pulse.run();
        pulse.run();
        h.runAtTickTime(8, () -> {
            h.assertTrue(Music.at(level, first).equals(Dance.IDLE), "single chord triggered dance");
            pulse.run();
        });
        h.runAtTickTime(16,pulse);
        h.runAtTickTime(21, () -> {
            var clock = ((PlushEntity)level.getBlockEntity(first)).clock();
            h.assertTrue(clock.beat()==8, "tempo not detected: " + clock);
            h.assertTrue(Music.at(level,source.east(17)).equals(Dance.IDLE), "out of range");
            level.setBlockAndUpdate(late,block.setValue(PlushBlock.LOWERED,true));
        });
        h.runAtTickTime(26, () -> {
            var a = (PlushEntity)level.getBlockEntity(first);
            var b = (PlushEntity)level.getBlockEntity(late);
            var copy = new PlushEntity(late, b.getBlockState());
            copy.loadWithComponents(b.getUpdateTag(level.registryAccess()),level.registryAccess());
            h.assertTrue(a.clock().equals(copy.clock()) && copy.clock().beat()==8, "late join clock");
            h.assertTrue(!a.saveWithFullMetadata(level.registryAccess()).contains("beat"), "saved transient dance");
        });
        h.runAtTickTime(55, () -> {
            var a = (PlushEntity)level.getBlockEntity(first);
            h.assertTrue(a.clock().sample(level.getGameTime(),0).equals(Dance.REST), "notes never stopped");
            level.setBlockAndUpdate(source, Blocks.JUKEBOX.defaultBlockState());
            ((JukeboxBlockEntity)level.getBlockEntity(source)).setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
        });
        h.runAtTickTime(63, () -> {
            var a = (PlushEntity)level.getBlockEntity(first);
            var b = (PlushEntity)level.getBlockEntity(late);
            h.assertTrue(a.clock().beat()==12 && a.clock().equals(b.clock()), "jukebox start " + a.clock());
            level.removeBlock(late,false);
        });
        h.runAtTickTime(79, () -> level.setBlockAndUpdate(late,block.setValue(PlushBlock.LOWERED,true)));
        h.runAtTickTime(84, () -> {
            var a = (PlushEntity)level.getBlockEntity(first);
            var b = (PlushEntity)level.getBlockEntity(late);
            h.assertTrue(a.clock().equals(b.clock()) && a.clock().stop()<0, "disc late join");
            ((JukeboxBlockEntity)level.getBlockEntity(source)).splitTheItem(1);
        });
        h.runAtTickTime(98, () -> {
            var a = (PlushEntity)level.getBlockEntity(first);
            h.assertTrue(a.clock().sample(level.getGameTime(),0).equals(Dance.REST), "disc never stopped");
            ((JukeboxBlockEntity)level.getBlockEntity(source)).setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
        });
        h.runAtTickTime(106, () -> {
            var box = (JukeboxBlockEntity)level.getBlockEntity(source);
            var song = JukeboxSong.fromStack(level.registryAccess(),box.getTheItem()).orElseThrow();
            h.assertTrue(Music.at(level,first).beat()==12, "disc replay failed");
            box.getSongPlayer().setSongWithoutPlaying(song, song.value().lengthInTicks()-4);
        });
        h.runAtTickTime(139, () -> {
            var box = (JukeboxBlockEntity)level.getBlockEntity(source);
            var a = (PlushEntity)level.getBlockEntity(first);
            h.assertTrue(!box.getTheItem().isEmpty() && !box.getSongPlayer().isPlaying(), "expected finished disc");
            h.assertTrue(a.clock().sample(level.getGameTime(),0).equals(Dance.REST), "dance after song end");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void danceMath(GameTestHelper h) {
        long origin = 9000000000L;
        for (int beat=8; beat<=24; beat++) {
            var clock = new Dance(origin,beat,-1);
            for (int frame=0;frame<600;frame++) {
                var p = clock.sample(origin+frame/4,(frame%4)/4f);
                h.assertTrue(p.height()>=.7299 && p.height()<=1.1501, "bounce bounds");
                h.assertTrue(Math.abs(p.width()*p.width()*p.height()-1)<.0001, "volume");
                for (double base : new double[]{0,-.5}) {
                    var matrix = new org.joml.Matrix4f().translate(.5f,(float)base,.5f)
                            .rotateY((float)Math.toRadians(p.degrees())).scale(p.width(),p.height(),p.width())
                            .translate(-.5f,0,-.5f);
                    h.assertTrue(matrix.transformPosition(.2f,0,.7f,new org.joml.Vector3f()).y==base, "floor drift");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void motion(GameTestHelper h) {
        for (int roll=0;roll<4;roll++) {
            var kind = Squeeze.choose(roll);
            var held = Squeeze.sample(kind,1,-1);
            h.assertTrue(Math.abs(held.radians())<=.2701 && held.height()>.659, "motion limit");
            h.assertTrue(Squeeze.sample(kind,1,1.5).equals(Squeeze.REST), "did not settle");
            for (int frame=0;frame<90;frame++) {
                var pose = Squeeze.sample(kind,1,frame/60.0);
                var bend = Squeeze.Bend.of(pose.radians());
                h.assertTrue(bend.x(.4f,0)==.4f && bend.y(.4f,0)==0, "anchor moved");
            }
        }
        h.succeed();
    }
}
