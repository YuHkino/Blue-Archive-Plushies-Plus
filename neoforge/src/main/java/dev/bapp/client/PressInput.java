package dev.bapp.client;

import dev.bapp.PlushBlock;
import dev.bapp.PressPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Empty-hand right click on a placed doll: press on entry, heartbeat while held, release on exit.
 */
final class PressInput {
    private static BlockPos held;
    private static Level heldLevel;

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            held = null;
            heldLevel = null;
            return;
        }
        if (heldLevel != mc.level) {
            held = null;
            heldLevel = mc.level;
        }
        BlockPos target = target(mc);
        if (target == null || !target.equals(held)) {
            if (held != null) {
                PressPacket.send(held, false, false);
            }
            if (target != null) {
                PressPacket.send(target, true, true);
            }
            held = target;
        } else {
            PressPacket.send(held, true, false);
        }
    }

    private static BlockPos target(Minecraft mc) {
        if (mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || !mc.options.keyUse.isDown()) {
            return null;
        }
        LocalPlayer player = mc.player;
        if (player.isSpectator()
                || player.isUsingItem()
                || player.isSecondaryUseActive()
                || !player.getMainHandItem().isEmpty()) {
            return null;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        return mc.level.getBlockState(pos).getBlock() instanceof PlushBlock ? pos : null;
    }
}
