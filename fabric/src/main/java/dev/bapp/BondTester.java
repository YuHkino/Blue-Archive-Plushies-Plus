package dev.bapp;

import dev.bapp.core.Bond;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** Reusable creative inventory tools for testing a single offhand plush. */
public final class BondTester extends Item {
    private static final String KEY = Bapp.ID + ".bond_test.";
    private final int step;

    public BondTester(boolean increase) {
        super(new Properties().stacksTo(1));
        step = increase ? 1 : -1;
    }

    static boolean allowed(Player player) {
        var server = player.getServer();
        boolean creativeSingleplayer =
                player.isCreative() && server != null && !server.isDedicatedServer();
        return allowed(
                PartnerSettings.enabled("enableBondTools", false),
                PartnerSettings.enabled("bondToolsRequireOp", true),
                player.hasPermissions(2),
                creativeSingleplayer);
    }

    public static boolean allowed(
            boolean enabled,
            boolean requireOp,
            boolean hasPermission,
            boolean creativeSingleplayer) {
        return enabled && (!requireOp || hasPermission || creativeSingleplayer);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        var tool = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) {
            return InteractionResultHolder.fail(tool);
        }
        var target = player.getOffhandItem();
        if (!(target.getItem() instanceof PlushItem) || target.getCount() != 1) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(KEY + "target"), true);
            }
            return InteractionResultHolder.fail(tool);
        }
        if (!level.isClientSide) {
            if (!allowed(player)) {
                player.displayClientMessage(Component.translatable(KEY + "disabled"), true);
                return InteractionResultHolder.fail(tool);
            }
            int units =
                    PartnerLife.adjustTestBond(
                            player, target, step * (player.isShiftKeyDown() ? 100 : 1));
            if (units < 0) {
                player.displayClientMessage(Component.translatable(KEY + "denied"), true);
                return InteractionResultHolder.fail(tool);
            }
            player.displayClientMessage(
                    Component.translatable(
                            KEY + "result",
                            target.getHoverName(),
                            units / Bond.UNIT,
                            Bond.MAX / Bond.UNIT,
                            Bond.level(units)),
                    true);
        }
        return InteractionResultHolder.sidedSuccess(tool, level.isClientSide);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable(KEY + "target").withStyle(ChatFormatting.GRAY));
        lines.add(
                Component.translatable(
                                KEY + "hint", step > 0 ? "+1" : "-1", step > 0 ? "+100" : "-100")
                        .withStyle(step > 0 ? ChatFormatting.RED : ChatFormatting.BLUE));
    }
}
