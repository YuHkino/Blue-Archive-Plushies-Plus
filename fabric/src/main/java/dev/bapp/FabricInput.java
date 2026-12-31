package dev.bapp;

import dev.bapp.core.Squeeze;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;

final class FabricInput {
    private record Grip(Squeeze.Kind kind, long start, long last) {}

    private static final Map<ItemStack, Grip> active = new IdentityHashMap<>();
    private static ClientLevel level;
    private static final int PRESS_REFRESH_TICKS = 3;
    private static final int GRIP_RETENTION_TICKS = 31;
    private static BlockPos pressed;
    private static long tick;

    static void tick(Minecraft mc) {
        if (level != mc.level) {
            level = mc.level;
            active.clear();
            pressed = null;
        }
        if (level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        tick++;
        active.values().removeIf(grip -> tick - grip.last > GRIP_RETENTION_TICKS);
        for (var p : level.players()) {
            var stack = p.getUseItem();
            if (!p.isUsingItem() || !(stack.getItem() instanceof PlushItem)) {
                continue;
            }
            var old = active.get(stack);
            if (old == null || old.last < tick - 1) {
                active.put(
                        stack,
                        new Grip(
                                FabricClient.PREFERENCES.side
                                        ? Squeeze.choose(ThreadLocalRandom.current().nextInt(4))
                                        : Squeeze.Kind.PRESS,
                                tick,
                                tick));
            } else {
                active.put(stack, new Grip(old.kind, old.start, tick));
            }
        }
        BlockPos target = pressTarget(mc);
        if (!ClientPlayNetworking.canSend(PressIntent.TYPE)) {
            return;
        }
        if (pressed != null && !pressed.equals(target)) {
            ClientPlayNetworking.send(new PressIntent(pressed, false));
        }
        if (target != null && tick % PRESS_REFRESH_TICKS == 0) {
            ClientPlayNetworking.send(new PressIntent(target, true));
        }
        pressed = target;
    }

    private static BlockPos pressTarget(Minecraft mc) {
        var player = mc.player;
        if (mc.screen != null || !mc.options.keyUse.isDown() || !mc.mouseHandler.isMouseGrabbed()) {
            return null;
        }
        if (player.isUsingItem()
                || player.isSpectator()
                || player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty()) {
            return null;
        }
        if (mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && level.getBlockState(hit.getBlockPos()).getBlock() instanceof PlushBlock) {
            return hit.getBlockPos();
        }
        return null;
    }

    static Squeeze.Pose pose(ItemStack stack) {
        var m = active.get(stack);
        if (m == null) {
            return Squeeze.REST;
        }
        double now = tick + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return Squeeze.sample(
                m.kind, (Math.min(now, m.last + 1) - m.start) / 20, (now - m.last - 1) / 20);
    }
}
