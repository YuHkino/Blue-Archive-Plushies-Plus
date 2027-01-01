package dev.bapp;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class PlushBlock extends Block implements EntityBlock {
    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
    public static final BooleanProperty LOWERED = BooleanProperty.create("lowered");
    private static final VoxelShape NORMAL = box(1, 0, 1, 15, 14, 15);
    private static final VoxelShape LOW = NORMAL.move(0, -.5, 0);

    public PlushBlock() {
        super(
                Properties.of()
                        .noOcclusion()
                        .noCollission()
                        .instabreak()
                        .sound(SoundType.WOOL)
                        .pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(ROTATION, 0).setValue(LOWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ROTATION, LOWERED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlushEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (ctx.getLevel() instanceof ServerLevel world
                && PartnerLedger.get(world).occupant(world, ctx.getClickedPos()) != null) {
            return null;
        }
        BlockPos base = ctx.getClickedPos().below();
        BlockState support = ctx.getLevel().getBlockState(base);
        int step = Mth.floor(ctx.getRotation() * 16 / 360 + .5) & 15;
        return defaultBlockState().setValue(ROTATION, step).setValue(LOWERED, bottomSlab(support));
    }

    static boolean bottomSlab(BlockState state) {
        return state.getBlock() instanceof SlabBlock
                && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                && state.getFluidState().isEmpty();
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState base = level.getBlockState(pos.below());
        return bottomSlab(base) || base.isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState adjacent,
            LevelAccessor level,
            BlockPos pos,
            BlockPos other) {
        if (side != Direction.DOWN) {
            return state;
        }
        return canSurvive(state, level, pos)
                ? state.setValue(LOWERED, bottomSlab(adjacent))
                : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(LOWERED) ? LOW : NORMAL;
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlushEntity doll) {
            doll.store(stack);

            if (placer instanceof Player player) {
                VariantUnlocks.signalBase(player, doll.target(), "place", "");
            }
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof PlushEntity doll) {
            doll.checkRelease(level.getGameTime());
        }
    }

    @Override
    protected void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this)
                && level instanceof ServerLevel world
                && level.getBlockEntity(pos) instanceof PlushEntity doll) {
            doll.removed(world);
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PlushEntity doll
                && doll.mayDrop(params.getLevel())) {
            return List.of(doll.copy());
        }
        return List.of();
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown() && (!player.mayBuild() || !level.mayInteract(player, pos))) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlushEntity doll) {
            if (!doll.validPlacement() || !PartnerSettings.allowed(player, doll.copy())) {
                return InteractionResult.FAIL;
            }
            if (player.isShiftKeyDown()) {
                var stack = doll.copy();
                if (Partners.numbered(stack)
                        && Partners.conflict(
                                (ServerLevel) level, player, Partners.id(stack), null)) {
                    return InteractionResult.FAIL;
                }
                if (!level.removeBlock(pos, false)) {
                    return InteractionResult.FAIL;
                }
                VariantUnlocks.signalBase(player, doll.target(), "retrieve", "");
                player.getInventory().placeItemBackInInventory(stack);
            } else if (!doll.begin(player.getUUID(), level.getGameTime())) {
                return InteractionResult.FAIL;
            } else {
                PartnerLife.event(player, doll.copy(), "hug");
                var clock = Music.at(level, pos);
                VariantUnlocks.press(
                        player, doll.target(), clock.beat() > 0 && clock.stop() < 0, doll);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
