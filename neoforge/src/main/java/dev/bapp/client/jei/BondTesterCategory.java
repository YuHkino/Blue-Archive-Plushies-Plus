package dev.bapp.client.jei;

import dev.bapp.Bapp;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class BondTesterCategory implements IRecipeCategory<BondTesterGuide> {
    private final RecipeType<BondTesterGuide> type;
    private final IDrawable icon;

    BondTesterCategory(RecipeType<BondTesterGuide> type, IDrawable icon) {
        this.type = type;
        this.icon = icon;
    }

    static List<BondTesterGuide> entries() {
        return List.of(
                new BondTesterGuide(
                        ResourceLocation.fromNamespaceAndPath(Bapp.ID, "bond_test/plus"),
                        new ItemStack(Bapp.BOND_PLUS.get()),
                        true),
                new BondTesterGuide(
                        ResourceLocation.fromNamespaceAndPath(Bapp.ID, "bond_test/minus"),
                        new ItemStack(Bapp.BOND_MINUS.get()),
                        false));
    }

    @Override
    public RecipeType<BondTesterGuide> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(Bapp.ID + ".viewer.bond_test");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return 176;
    }

    @Override
    public int getHeight() {
        return 98;
    }

    @Override
    public ResourceLocation getRegistryName(BondTesterGuide guide) {
        return guide.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, BondTesterGuide guide, IFocusGroup focuses) {
        layout.addOutputSlot(6, 8).setOutputSlotBackground().addItemStack(guide.item());
    }

    @Override
    public void draw(
            BondTesterGuide guide,
            IRecipeSlotsView slots,
            GuiGraphics graphics,
            double mouseX,
            double mouseY) {
        var font = Minecraft.getInstance().font;
        var mode =
                Component.translatable(
                        Bapp.ID + ".viewer.bond_test." + (guide.increase() ? "plus" : "minus"));
        int y = 7;
        var modeLines = font.split(mode, 144);
        for (var line : modeLines) {
            graphics.drawString(
                    font, line, 31, y, guide.increase() ? 0xffb33155 : 0xff315eac, false);
            y += 10;
        }
        var lines =
                List.of(
                        Component.translatable(Bapp.ID + ".viewer.bond_test.hold"),
                        Component.translatable(Bapp.ID + ".viewer.bond_test.action"),
                        Component.translatable(Bapp.ID + ".viewer.bond_test.access"));
        y = Math.max(31, y + 5);
        for (var line : lines) {
            for (var wrapped : font.split(line, 168)) {
                graphics.drawString(font, wrapped, 4, y, 0xff294663, false);
                y += 10;
            }
        }
    }
}
