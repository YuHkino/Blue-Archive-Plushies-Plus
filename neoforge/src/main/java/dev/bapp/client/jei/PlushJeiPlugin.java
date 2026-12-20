package dev.bapp.client.jei;

import dev.bapp.Bapp;
import dev.bapp.SewingRecipes.*;
import dev.bapp.client.SewingScreen;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Discovered by JEI. No common or client setup class links to this package. */
@JeiPlugin
public final class PlushJeiPlugin implements IModPlugin {
    private final Map<Kind,RecipeType<Entry>> types=new EnumMap<>(Kind.class);

    public PlushJeiPlugin() {
        for (var kind:Kind.values())
            types.put(kind,RecipeType.create(Bapp.ID,kind.id,Entry.class));
    }

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID,"sewing_station");
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        types.forEach((kind,type) -> {
            Item icon=switch(kind) {
                case SEW -> Bapp.MACHINE.get();
                case UPGRADE -> Items.AMETHYST_SHARD;
                case CHARGE -> Items.TOTEM_OF_UNDYING;
            };
            registration.addRecipeCategories(new SewingCategory(type,gui.createDrawableItemStack(new ItemStack(icon))));
        });
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        types.forEach((kind,type) -> registration.addRecipes(type,kind.entries()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(Bapp.MACHINE.get(),types.values().toArray(RecipeType<?>[]::new));
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(SewingScreen.class,6,1,262,18,types.values().toArray(RecipeType<?>[]::new));
    }

    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        for (var type:types.values())
            registration.addRecipeTransferHandler(new SewingTransfer(type,registration.getTransferHelper()),type);
    }
}
