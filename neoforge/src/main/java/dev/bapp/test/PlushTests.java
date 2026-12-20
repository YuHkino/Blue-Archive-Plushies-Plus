package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Squeeze;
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
        h.assertTrue(Bapp.PLUSHIES.size() >= 3, "missing catalogue");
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
