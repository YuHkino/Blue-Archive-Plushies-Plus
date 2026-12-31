package dev.bapp.probe;

import dev.bapp.core.Press;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Disposable cross-loader sample: no NeoForge registries, player saves or private assets. */
public final class DollProbe extends Block {
    public static final String ID = "bapp_probe";
    static final BooleanProperty PRESSED = BooleanProperty.create("pressed");

    public DollProbe() {
        super(Properties.of().noOcclusion().strength(0.5f));
        registerDefaultState(defaultBlockState().setValue(PRESSED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PRESSED);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, state.cycle(PRESSED));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static void verify(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath(ID, "hina");
        var block = BuiltInRegistries.BLOCK.get(id);
        h.assertTrue(
                block instanceof DollProbe && block.asItem() == BuiltInRegistries.ITEM.get(id),
                "registry");
        var input =
                CraftingInput.of(
                        2,
                        1,
                        List.of(new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.STRING)));
        var recipe = level.getRecipeManager().byKey(id).orElseThrow().value();
        h.assertTrue(recipe instanceof CraftingRecipe, "recipe");
        var craft = (CraftingRecipe) recipe;
        h.assertTrue(craft.matches(input, level), "ingredients");
        var stack = craft.assemble(input, level.registryAccess());
        h.assertTrue(stack.is(block.asItem()) && stack.getCount() == 1, "output");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(1, 1, 1);
        h.setBlock(pos.below(), Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var base = h.absolutePos(pos.below());
        var hit =
                new BlockHitResult(
                        base.getCenter().add(0, .5, 0),
                        net.minecraft.core.Direction.UP,
                        base,
                        false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(h.getBlockState(pos).is(block) && stack.isEmpty(), "placement");
        h.useBlock(pos, player);
        var state = h.getBlockState(pos);
        h.assertTrue(
                state.getValue(PRESSED) && new Press(0, -1).squash(20, 0).height() < 1,
                "interaction");
        var path = java.nio.file.Files.createTempFile(java.nio.file.Path.of("."), "probe-", ".nbt");
        NbtIo.writeCompressed(NbtUtils.writeBlockState(state), path);
        var saved = NbtIo.readCompressed(path, NbtAccounter.create(65536));
        var restored = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved);
        h.assertTrue(restored.equals(state), "block state NBT");
        h.setBlock(pos, restored);
        h.useBlock(pos, player);
        h.assertTrue(!h.getBlockState(pos).getValue(PRESSED), "release");
        System.out.println("BAPP_PROBE_PASS: registry recipe placement press nbt release");
        h.succeed();
    }
}
