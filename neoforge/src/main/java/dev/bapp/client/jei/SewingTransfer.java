package dev.bapp.client.jei;

import dev.bapp.*;
import dev.bapp.SewingRecipes.Entry;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;

record SewingTransfer(RecipeType<Entry> type, IRecipeTransferHandlerHelper helper)
        implements IRecipeTransferHandler<SewingMenu, Entry> {
    @Override
    public Class<? extends SewingMenu> getContainerClass() {
        return SewingMenu.class;
    }

    @Override
    public Optional<MenuType<SewingMenu>> getMenuType() {
        return Optional.of(Bapp.SEWING.get());
    }

    @Override
    public RecipeType<Entry> getRecipeType() {
        return type;
    }

    @Override
    public IRecipeTransferError transferRecipe(
            SewingMenu menu,
            Entry recipe,
            IRecipeSlotsView slots,
            Player player,
            boolean maxTransfer,
            boolean doTransfer) {
        if (player.containerMenu != menu || player.isSpectator()) {
            return helper.createInternalError();
        }
        var plan = recipe.plan(menu);
        if (plan.error() != null) {
            return helper.createUserErrorWithTooltip(
                    Component.translatable(Bapp.ID + ".viewer." + plan.error()));
        }
        if (doTransfer) {
            if (plan.moveSlot() >= 0) {
                var mode = Minecraft.getInstance().gameMode;
                if (mode == null) {
                    return helper.createInternalError();
                }
                mode.handleInventoryMouseClick(
                        menu.containerId, plan.moveSlot(), 0, ClickType.QUICK_MOVE, player);
            }
            menu.preview(plan);
        }
        // Materials remain in inventory until the user confirms through the station.
        return null;
    }
}
