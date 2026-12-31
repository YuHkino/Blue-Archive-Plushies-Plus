package dev.bapp;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public class SewingStation extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LOWERED = PlushBlock.LOWERED;
    private static final VoxelShape NS = box(0, 0, 3, 16, 15, 13.25);
    private static final VoxelShape EW = box(3, 0, 0, 13.25, 15, 16);

    private static final VoxelShape LOW_NS = NS.move(0, -.5, 0), LOW_EW = EW.move(0, -.5, 0);

    public SewingStation() {
        super(Properties.of().strength(1.8f).sound(SoundType.METAL).noOcclusion());
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.SOUTH).setValue(LOWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var support = context.getLevel().getBlockState(context.getClickedPos().below());
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(LOWERED, PlushBlock.bottomSlab(support));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
        var base = world.getBlockState(pos.below());
        return PlushBlock.bottomSlab(base) || base.isFaceSturdy(world, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState adjacent,
            LevelAccessor world,
            BlockPos pos,
            BlockPos other) {
        if (side != Direction.DOWN) {
            return state;
        }
        return canSurvive(state, world, pos)
                ? state.setValue(LOWERED, PlushBlock.bottomSlab(adjacent))
                : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        boolean ns = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        return state.getValue(LOWERED) ? (ns ? LOW_NS : LOW_EW) : (ns ? NS : EW);
    }

    protected MenuProvider menu(ContainerLevelAccess access) {
        return new SimpleMenuProvider(
                (id, inv, user) -> new SewingMenu(id, inv, access), getName());
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!world.isClientSide && !player.isSpectator()) {
            // Old worlds have no lowered property. Repair existing stations when first opened.
            boolean lowered = PlushBlock.bottomSlab(world.getBlockState(pos.below()));
            if (state.getValue(LOWERED) != lowered) {
                world.setBlockAndUpdate(pos, state.setValue(LOWERED, lowered));
            }
            player.openMenu(menu(ContainerLevelAccess.create(world, pos)));
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
