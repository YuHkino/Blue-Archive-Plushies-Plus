package dev.bapp;

import net.minecraft.core.Direction;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

final class PlushItem extends BlockItem implements Equipable {
    PlushItem(PlushBlock block) { super(block,new Item.Properties().stacksTo(16)); }
    @Override public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.HEAD; }
    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 72000; }
    @Override public InteractionResult useOn(UseOnContext context) {
        return context.getClickedFace()==Direction.UP ? super.useOn(context) : InteractionResult.PASS;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
