package dev.bapp;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class FrameGuard {
    static void init() {
        ServerEntityEvents.ENTITY_LOAD.register(
                (e, w) -> {
                    if (e instanceof ItemFrame frame) {
                        track(frame, true);
                    }
                });
        ServerEntityEvents.ENTITY_UNLOAD.register(
                (e, w) -> {
                    if (e instanceof ItemFrame frame) {
                        track(frame, false);
                    }
                });
    }

    public static void track(ItemFrame frame, boolean present) {
        if (frame.level() instanceof ServerLevel world
                && FabricPartners.numbered(frame.getItem())) {
            FabricLedger.get(world).frame(frame.getUUID(), frame.getItem(), present);
        }
    }

    public static boolean allowed(ItemFrame frame, Player p, InteractionHand hand) {
        var stack = p.getItemInHand(hand);
        if (!frame.getItem().isEmpty()) {
            return PartnerSettings.allowed(p, frame.getItem());
        }
        return !(frame.level() instanceof ServerLevel world)
                || !(stack.getItem() instanceof PlushItem)
                || FabricPartners.canPlace(world, p, stack);
    }

    public static void placed(ItemFrame frame, Player p, InteractionHand hand) {
        if (!(frame.level() instanceof ServerLevel)
                || !(frame.getItem().getItem() instanceof PlushItem)) {
            return;
        }
        track(frame, true);
        if (p.hasInfiniteMaterials() && FabricPartners.numbered(frame.getItem())) {
            p.setItemInHand(hand, FabricPartners.creativeCopy(p, frame.getItem()));
        }
        if (!frame.getDirection().getAxis().isHorizontal()) {
            frame.setRotation(
                    rotationFor(
                            frame.getDirection(),
                            p.getX() - frame.getX(),
                            p.getZ() - frame.getZ(),
                            p.getYRot()));
        }
    }

    public static ItemStack pick(ItemStack stack) {
        return FabricPartners.numbered(stack) ? FabricPartners.plainCopy(stack) : stack;
    }

    public static boolean partner(ItemFrame frame) {
        return FabricPartners.numbered(frame.getItem());
    }

    static int rotationFor(Direction direction, double dx, double dz, float playerYaw) {
        if (direction.getAxis().isHorizontal()) {
            return 0;
        }
        if (dx * dx + dz * dz < 1.0e-8) {
            double yaw = Math.toRadians(playerYaw);
            dx = Math.sin(yaw);
            dz = -Math.cos(yaw);
        }
        double bearing = Math.atan2(dx, -dz);
        int steps = (int) Math.round(bearing / (Math.PI / 4));
        return Math.floorMod(direction == Direction.DOWN ? 4 - steps : 4 + steps, 8);
    }
}
