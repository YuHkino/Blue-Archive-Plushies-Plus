package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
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

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!ordinary(context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!ordinary(stack)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        VariantUnlocks.signalBase(player, Bapp.role(stack), "squeeze", "");
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new PlushClient.Hand());
    }

    static boolean ordinary(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return !tag.contains(CompanionIdentity.SERIAL) && !tag.contains(CompanionIdentity.HOLDER);
    }
}
