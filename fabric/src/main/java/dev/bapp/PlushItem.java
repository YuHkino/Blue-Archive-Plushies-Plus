package dev.bapp;

import net.minecraft.core.Direction;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class PlushItem extends BlockItem implements Equipable {
    public static boolean squeezing(Player p,InteractionHand hand) {
        return p!=null && p.isUsingItem() && p.getUsedItemHand()==hand && p.getUseItem().getItem() instanceof PlushItem;
    }
    PlushItem(PlushBlock block) { super(block,new Item.Properties().stacksTo(16)); }
    @Override public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.HEAD; }
    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 72000; }
    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if(!level.isClientSide && getUseDuration(stack,user)-remaining==12) VoiceCue.send(user,stack,"hold");
    }
    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int remaining) {
        if(!level.isClientSide && user instanceof Player p) {
            int duration=getUseDuration(stack,user)-remaining;
            VoiceCue.send(p,stack,duration<4?"chat":"release");
            if(duration<4) return;
            PartnerLife.event(p,stack,"hug");
            Patterns.signal(p,this,"squeeze","");
        }
    }
    @Override public InteractionResult place(net.minecraft.world.item.context.BlockPlaceContext context) {
        var stack=context.getItemInHand();
        var player=context.getPlayer();
        if(context.getLevel() instanceof net.minecraft.server.level.ServerLevel world
                && !FabricPartners.canPlace(world,player,stack)) return InteractionResult.FAIL;
        // BlockItem normally retains a creative stack. A numbered doll must move, never clone.
        boolean consume=player!=null && player.getAbilities().instabuild && FabricPartners.numbered(stack);
        var result=super.place(context);
        if(consume && result.consumesAction() && !context.getLevel().isClientSide) {
            // Creative game mode restores the count on its old stack object after useOn.
            if(player.getItemInHand(context.getHand())==stack) player.setItemInHand(context.getHand(),ItemStack.EMPTY);
            stack.setCount(0);
        }
        return result;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines,TooltipFlag flags) {
        super.appendHoverText(stack,context,lines,flags);
        if(PartnerRescue.charged(stack)) lines.add(PartnerCommands.text("charged"));
        var effect=PartnerBuffs.choices.get(PartnerBuffs.choice(stack));
        if(effect!=null) lines.add(effect.value().getDisplayName());
        if(FabricPartners.numbered(stack)) lines.add(net.minecraft.network.chat.Component.translatable(
                Bapp.ID+".album.shortId",CompanionIdentity.shortId(FabricPartners.id(stack))));
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        return context.getClickedFace()==Direction.UP ? super.useOn(context) : InteractionResult.PASS;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(!PartnerSettings.allowed(player,stack)) return InteractionResultHolder.fail(stack);
        var other=player.getItemInHand(hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND);
        if(player.isShiftKeyDown() && other.is(Items.TOTEM_OF_UNDYING)) {
            if(!level.isClientSide) {
                boolean charged=PartnerRescue.charged(stack);
                player.displayClientMessage(PartnerCommands.text(charged?"already_charged":
                        PartnerRescue.charge(player,stack,other)?"charged":"fabric.charge"),true);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
