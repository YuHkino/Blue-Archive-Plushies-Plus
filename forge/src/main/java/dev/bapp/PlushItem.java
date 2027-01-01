package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class PlushItem extends BlockItem implements Equipable {
    private static final int MAX_USE_TICKS = 60 * 60 * 20;

    public static boolean squeezing(Player p, InteractionHand hand) {
        return p != null
                && p.isUsingItem()
                && p.getUsedItemHand() == hand
                && p.getUseItem().getItem() instanceof PlushItem;
    }

    PlushItem(PlushBlock block) {
        super(block, new Item.Properties().stacksTo(16));
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return MAX_USE_TICKS;
    }

    private static final int HOLD_CUE_TICKS = 12;
    private static final int TAP_TICKS = 4;

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!level.isClientSide && getUseDuration(stack, user) - remaining == HOLD_CUE_TICKS) {
            VoiceCue.send(user, stack, "hold");
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!level.isClientSide) {
            int ticks = getUseDuration(stack, user) - remaining;
            VoiceCue.send(user, stack, ticks < TAP_TICKS ? "chat" : "release");
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        var stack = context.getItemInHand();
        var player = context.getPlayer();
        if (context.getLevel() instanceof ServerLevel world
                && !Partners.canPlace(world, player, stack)) {
            return InteractionResult.FAIL;
        }
        var original =
                player != null
                                && player.getAbilities().instabuild
                                && !context.getLevel().isClientSide
                                && Partners.numbered(stack)
                        ? stack.copy()
                        : ItemStack.EMPTY;
        var result = super.place(context);
        if (!original.isEmpty() && result.consumesAction()) {
            // Creative game mode restores the count on its old stack object after useOn.
            if (player.getItemInHand(context.getHand()) == stack) {
                player.setItemInHand(context.getHand(), Partners.creativeCopy(player, original));
            }
            stack.setCount(0);
        }
        return result;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!Partners.standard(stack)
                && (!Partners.numbered(stack)
                        || level instanceof ServerLevel world
                                && !Partners.canPlace(world, player, stack))) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            PartnerLife.event(player, stack, "hug");
        }
        VariantUnlocks.signalBase(player, Bapp.role(stack), "squeeze", "");
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new PlushClient.Hand());
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        return entity.getY() < entity.level().getMinBuildHeight() - 40
                && PartnerRecovery.expiring(entity, true);
    }

    @Override
    public void onDestroyed(ItemEntity entity, DamageSource damage) {
        if (!PartnerRecovery.destroyed(entity, damage)) {
            super.onDestroyed(entity, damage);
        }
    }
}
