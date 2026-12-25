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

    static void removed(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if(event.getEntity() instanceof ItemFrame frame && event.getLevel() instanceof ServerLevel level
                && frame.getRemovalReason()!=null && frame.getRemovalReason().shouldDestroy())
            CompanionLedger.get(level).presence.removed(frame);
    }

    static void attack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if(event.getTarget() instanceof ItemFrame frame && frame.level() instanceof ServerLevel level
                && frame.getItem().getItem() instanceof PlushItem) {
            if(!ServiceDesk.permitted(event.getEntity(),frame.getItem())) event.setCanceled(true);
            else CompanionLedger.get(level).transit.checkAnchor(Companions.id(frame.getItem()));
        }
    }

    static void joined(EntityJoinLevelEvent event) {
        if(event.getEntity() instanceof ItemFrame frame && frame.level() instanceof ServerLevel level)
            if(!invalidate(frame,level)) observe(frame,level);
    }

    private static void observe(ItemFrame frame,ServerLevel level) {
        if(frame.getItem().getItem() instanceof PlushItem)
            CompanionLedger.get(level).presence.anchored(level,frame.getItem(),frame.blockPosition(),frame);
    }

    static boolean invalidate(ItemFrame frame,ServerLevel level) {
        ItemStack stack=frame.getItem();
        if(!(stack.getItem() instanceof PlushItem)
                || !CompanionLedger.get(level).safety.obsolete(stack)) return false;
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
        var player=event.getEntity();
        var held=event.getItemStack();
        if(!frame.getItem().isEmpty() || !(held.getItem() instanceof PlushItem)) return;
        // A legacy stack of unnumbered decorations may still be split by vanilla, one per frame.
        boolean plain=held.getCount()>1 && Companions.id(held)==null && Companions.holder(held)==null
                && Companions.generation(held)==0;
        if(!plain && !ServiceDesk.permitted(player,held)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        Companions.ensureSerial(player,held);
        var result=frame.interact(player,event.getHand());
        if(result!=InteractionResult.CONSUME || !(frame.getItem().getItem() instanceof PlushItem)) return;
        if(plain) {
            var placed=frame.getItem().copy();
            Companions.ensureSerial(player,placed);
            frame.setItem(placed,false);
        }
        observe(frame,level);
        ServiceDesk.of(player).acquired(frame.getItem());
        if(!plain && player.isCreative()) Companions.separate(player,held);
        if(!frame.getDirection().getAxis().isHorizontal())
            frame.setRotation(rotationFor(frame.getDirection(),player.getX()-frame.getX(),
                    player.getZ()-frame.getZ(),player.getYRot()));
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
