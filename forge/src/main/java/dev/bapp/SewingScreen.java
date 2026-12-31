package dev.bapp;

import dev.bapp.client.SewingPanel;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class SewingScreen extends SewingPanel<SewingMenu> {
    SewingScreen(SewingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, List.of(), 0, 0);
    }

    @Override
    protected boolean known(int index) {
        return menu.known(index);
    }

    @Override
    protected SewingCosts.Cost cost(int index) {
        return menu.prices.forId(RoleLifecycle.designs().get(index));
    }

    @Override
    protected int action(Action action) {
        return switch (action) {
            case LEARN -> SewingMenu.button(design, 0);
            case MAKE -> SewingMenu.button(design, copies);
            default -> -1;
        };
    }

    @Override
    protected boolean canPay(Action action) {
        var slots = minecraft.player.getInventory().items;
        return switch (action) {
            case LEARN ->
                    !known(design)
                            && !VariantUnlocks.special(RoleLifecycle.designs().get(design))
                            && slots.stream().anyMatch(stack -> stack.is(Bapp.PATTERN.get()));
            case MAKE ->
                    known(design)
                            && (minecraft.player.isCreative()
                                    || cost(design).pay(slots, false, copies));
            default -> false;
        };
    }

    @Override
    protected void extras(GuiGraphics graphics, int mx, int my) {
        var stack = TabletAccess.preview(RoleLifecycle.designs().get(design));
        graphics.renderItem(stack, SewingGrid.WORK_X, SewingGrid.WORK_Y);
        if (hit(SewingGrid.WORK_X, SewingGrid.WORK_Y, 16, 16, mx, my)) {
            tooltip = stack.getHoverName();
        }
    }

    // Ordinary sewing has no partner or recipe-transfer controls.
    @Override
    protected boolean registration() {
        return false;
    }

    @Override
    protected boolean eligible(ItemStack stack) {
        return false;
    }

    @Override
    protected boolean charged(ItemStack stack) {
        return false;
    }

    @Override
    protected boolean unlocked(ItemStack stack) {
        return false;
    }

    @Override
    protected int preferred(ItemStack stack) {
        return -1;
    }

    @Override
    protected int selected(ItemStack stack) {
        return -1;
    }

    @Override
    protected Component recommended(ItemStack stack) {
        return Component.empty();
    }

    @Override
    protected void preview() {}
}
