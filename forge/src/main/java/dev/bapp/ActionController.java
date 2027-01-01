package dev.bapp;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * No key binding. Right click opens the shared wheel, shift-use repeats the selected placed action.
 */
public final class ActionController extends Item {
    public ActionController() {
        super(new Properties().stacksTo(1));
    }

    public static boolean permitted(Player player, PlushEntity entity) {
        if (!player.isAlive()
                || player.isSpectator()
                || !player.mayBuild()
                || !player.getMainHandItem().is(Bapp.ACTION_CONTROLLER.get())) {
            return false;
        }
        if (entity == null) {
            return player.getOffhandItem().getItem() instanceof PlushItem
                    && RoleLifecycle.interactive(Motions.target(player.getOffhandItem()))
                    && player.getOffhandItem().getCount() == 1
                    && (player.level().isClientSide
                            || Partners.standard(player.getOffhandItem())
                            || (PartnerLife.owned(player, player.getOffhandItem())
                                    && Partners.canPlace(
                                            (ServerLevel) player.level(),
                                            player,
                                            player.getOffhandItem())));
        }
        return RoleLifecycle.interactive(entity.target())
                && entity.getLevel() == player.level()
                && !entity.isRemoved()
                && player.canInteractWithBlock(entity.getBlockPos(), 0)
                && player.level().mayInteract(player, entity.getBlockPos())
                && (player.level().isClientSide
                        || entity.validPlacement()
                                && (entity.standard() || PartnerLife.owned(player, entity.copy())));
    }

    public static boolean choose(Player player, PlushEntity entity, String id) {
        if (player.level().isClientSide || !permitted(player, entity)) {
            return false;
        }
        String target = entity == null ? Motions.target(player.getOffhandItem()) : entity.target();
        var action = Motions.catalogue().wheel().resolve(target, id);
        if (!action.id().equals(id)) {
            return false;
        }
        if (entity != null) {
            return entity.selectAction(id, player.level().getGameTime());
        }
        Motions.select(player.getOffhandItem(), id);
        player.getInventory().setChanged();
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel().getBlockEntity(context.getClickedPos())
                instanceof PlushEntity entity)) {
            return InteractionResult.PASS;
        }
        var player = context.getPlayer();
        if (player == null
                || context.getHand() != InteractionHand.MAIN_HAND
                || !permitted(player, entity)) {
            return InteractionResult.FAIL;
        }
        if (!context.getLevel().isClientSide) {
            if (player.isShiftKeyDown()) {
                choose(player, entity, entity.action());
                player.displayClientMessage(
                        Component.translatable(Bapp.ID + ".motion.applied"), true);
            } else if (player instanceof ServerPlayer server) {
                ActionWheel.open(server, entity);
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !permitted(player, null)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide && player instanceof ServerPlayer server) {
            ActionWheel.open(server, null);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(
                Component.translatable(Bapp.ID + ".action_controller.hint")
                        .withStyle(ChatFormatting.GRAY));
    }
}
