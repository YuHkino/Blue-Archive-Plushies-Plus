package dev.bapp;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class PosePin extends Item {
    static final String ANGLE = Bapp.ID + ":pinned_yaw";

    public PosePin() {
        super(new Properties().stacksTo(1));
    }

    public static boolean pinned(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(ANGLE);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        if (!(world.getBlockEntity(pos) instanceof PlushEntity plush)) {
            return InteractionResult.PASS;
        }
        var player = context.getPlayer();
        if (player == null
                || player.isSpectator()
                || !player.mayBuild()
                || !world.mayInteract(player, pos)) {
            return InteractionResult.FAIL;
        }
        if (!world.isClientSide) {
            if (!plush.validPlacement()
                    || !RoleLifecycle.interactive(plush.target())
                    || !plush.standard() && !PartnerLife.owned(player, plush.copy())) {
                return InteractionResult.FAIL;
            }
            boolean pinned = plush.togglePin(world.getGameTime());
            if (pinned) {
                PartnerLife.event(player, plush.copy(), "pin");
                VariantUnlocks.signalBase(player, plush.target(), "pin", "");
            }
            player.displayClientMessage(
                    Component.translatable(Bapp.ID + (pinned ? ".pin.lock" : ".pin.unlock")), true);
            world.playSound(
                    null,
                    pos,
                    SoundEvents.UI_LOOM_SELECT_PATTERN,
                    SoundSource.BLOCKS,
                    .5f,
                    pinned ? 1.25f : .85f);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable(Bapp.ID + ".pin.hint").withStyle(ChatFormatting.AQUA));
    }
}
