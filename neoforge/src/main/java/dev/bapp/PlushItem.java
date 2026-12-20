package dev.bapp;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class PlushItem extends BlockItem {
    public PlushItem(PlushBlock block) { super(block, new Item.Properties().stacksTo(1)); }
    @Override public void verifyComponentsAfterLoad(ItemStack stack) {
        super.verifyComponentsAfterLoad(stack);
        HeldBuffs.initialize(stack);
    }

    @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.HEAD; }

    @Override public void inventoryTick(ItemStack stack,Level level,Entity entity,int slot,boolean selected) {
        super.inventoryTick(stack,level,entity,slot,selected);
        if (!level.isClientSide && entity instanceof Player player)
            Patterns.collect(player,net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this).getPath());
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        return super.useOn(context);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (player.isShiftKeyDown() && other.is(Items.TOTEM_OF_UNDYING)) {
            boolean chargedNow = Rescue.charge(player, stack, other);
            if (!level.isClientSide) player.displayClientMessage(Component.translatable(Bapp.ID+(chargedNow ? ".charged" : ".already_charged")),true);
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flags) {
        super.appendHoverText(stack,context,lines,flags);
        boolean charged = Rescue.charged(stack);
        lines.add(Component.translatable(Bapp.ID+(charged ? ".charged" : ".charge_hint"))
                .withStyle(charged ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GRAY));
        HeldBuffs.Buff buff = HeldBuffs.forStack(stack);
        if (buff != null) lines.add(Component.translatable(Bapp.ID+".buff",buff.label()).withStyle(net.minecraft.ChatFormatting.BLUE));
        else lines.add(Component.translatable(Bapp.ID+(HeldBuffs.unlocked(stack) ? ".sew.off" : ".sew.locked"))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (getUseDuration(stack,user)-remaining == 12) Cue.send(user,this,"hold");
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        int duration = getUseDuration(stack,user)-remaining;
        Cue.send(user,this,duration < 4 ? "chat" : "release");
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }
}
