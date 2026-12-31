package dev.bapp.client.jei;

import dev.bapp.*;
import dev.bapp.SewingRecipes.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

record SewingCategory(RecipeType<Entry> type, IDrawable icon) implements IRecipeCategory<Entry> {
    private static Component tr(String key, Object... args) {
        return Component.translatable(Bapp.ID + ".viewer." + key, args);
    }

    @Override
    public RecipeType<Entry> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return tr(type.getUid().getPath());
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return 156;
    }

    @Override
    public int getHeight() {
        return 82;
    }

    @Override
    public ResourceLocation getRegistryName(Entry entry) {
        return entry.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Entry entry, IFocusGroup focuses) {
        var kind = entry.kind();
        var output =
                layout.addOutputSlot(122, 7)
                        .setOutputSlotBackground()
                        .addItemStacks(entry.outputs());
        if (kind == Kind.SEW) {
            layout.addSlot(RecipeIngredientRole.CATALYST, 10, 7)
                    .setStandardSlotBackground()
                    .addItemStack(entry.unlockHint())
                    .addRichTooltipCallback((slot, tooltip) -> tooltip.add(tr("once")));
        } else {
            var input =
                    layout.addInputSlot(10, 7)
                            .setStandardSlotBackground()
                            .addItemStacks(entry.inputs());
            layout.createFocusLink(input, output);
        }
        if (kind == Kind.SEW) {
            var cost = entry.cost();
            layout.addInputSlot(37, 7)
                    .setStandardSlotBackground()
                    .addItemStacks(cost.first().icons());
            layout.addInputSlot(64, 7)
                    .setStandardSlotBackground()
                    .addItemStacks(cost.second().icons());
            return;
        }
        layout.addInputSlot(kind == Kind.CHARGE ? 54 : 37, 7)
                .setStandardSlotBackground()
                .addItemStacks(kind.materials());
        if (kind.stringCount > 0) {
            layout.addInputSlot(64, 7)
                    .setStandardSlotBackground()
                    .addItemStack(new ItemStack(Items.STRING, kind.stringCount));
        }
    }

    @Override
    public void draw(Entry entry, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
        var font = Minecraft.getInstance().font;
        g.fill(1, 29, 155, 30, 0xff6192a6);
        g.fill(1, 32, 140, 80, 0xffe5f4fc);
        g.fill(1, 32, 3, 80, 0xff12a9cf);
        g.fill(88, 14, 108, 16, 0xff17679b);
        for (int i = 0; i < 5; i++) {
            g.fill(104 + i, 10 + i, 106 + i, 20 - i, 0xff17679b);
        }
        Component hint =
                switch (entry.kind()) {
                    case SEW ->
                            VariantUnlocks.special(entry.design())
                                    ? VariantUnlocks.hint(entry.design())
                                    : tr("standard");
                    case UPGRADE -> tr("choice", entry.buff().label());
                    case CHARGE -> tr("guardian");
                };
        float scale = 1;
        var lines = font.split(hint, 130);
        while (lines.size() * 10 * scale > 44 && scale > .5f) {
            scale -= .05f;
            lines = font.split(hint, (int) (130 / scale));
        }
        g.pose().pushPose();
        g.pose().translate(7, 35, 0);
        g.pose().scale(scale, scale, 1);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), 0, i * 10, 0xff203e60, false);
        }
        g.pose().popPose();
    }
}
