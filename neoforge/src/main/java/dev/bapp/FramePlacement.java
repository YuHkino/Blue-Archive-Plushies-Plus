package dev.bapp;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Keeps the plush upright in floor and ceiling frames, facing the player who placed it. */
final class FramePlacement {
    private FramePlacement() {}

    static void joined(EntityJoinLevelEvent event) {
        if(event.getEntity() instanceof ItemFrame frame && frame.level() instanceof ServerLevel level)
            invalidate(frame,level);
    }

    static boolean invalidate(ItemFrame frame,ServerLevel level) {
        ItemStack stack=frame.getItem();
        if(!(stack.getItem() instanceof PlushItem)
                || !CompanionLedger.get(level).retired(java.util.Objects.toString(Companions.id(stack),""))) return false;
        frame.setItem(ItemStack.EMPTY);
        frame.setRotation(0);
        return true;
    }

    static void interact(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !(event.getTarget() instanceof ItemFrame frame)) return;
        var level=(ServerLevel)event.getEntity().level();
        if(invalidate(frame,level)) {
            event.setCancellationResult(InteractionResult.PASS);
            event.setCanceled(true);
            return;
        }
        if(event.getItemStack().getItem() instanceof PlushItem
                && CompanionLedger.get(level).retired(java.util.Objects.toString(
                        Companions.id(event.getItemStack()),""))) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        if (!frame.getItem().isEmpty() || !(event.getItemStack().getItem() instanceof PlushItem)
                || frame.getDirection().getAxis().isHorizontal()) return;

        var result = frame.interact(event.getEntity(), event.getHand());
        if (result != InteractionResult.CONSUME) return;
        var player = event.getEntity();
        frame.setRotation(rotationFor(frame.getDirection(), player.getX() - frame.getX(),
                player.getZ() - frame.getZ(), player.getYRot()));
        event.setCancellationResult(result);
        event.setCanceled(true);
    }

    static int rotationFor(Direction direction, double dx, double dz, float playerYaw) {
        if (direction.getAxis().isHorizontal()) return 0;
        if (dx * dx + dz * dz < 1.0e-8) {
            double yaw = Math.toRadians(playerYaw);
            dx = Math.sin(yaw);
            dz = -Math.cos(yaw);
        }
        double bearing = Math.atan2(dx, -dz);
        int steps = (int)Math.round(bearing / (Math.PI / 4));
        return Math.floorMod(direction == Direction.DOWN ? 4 - steps : 4 + steps, 8);
    }
}
