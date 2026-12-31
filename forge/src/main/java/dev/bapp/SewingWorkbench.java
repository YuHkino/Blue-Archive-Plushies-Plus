package dev.bapp;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Attach the price snapshot to Forge's menu-open packet. */
final class SewingWorkbench extends SewingStation {
    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator()) {
            var prices = SewingMenu.snapshot();
            if (prices == null) {
                return InteractionResult.FAIL;
            }
            serverPlayer.openMenu(
                    menu(ContainerLevelAccess.create(level, pos)), buf -> buf.writeBytes(prices));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
