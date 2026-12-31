package dev.bapp.client.jei;

import dev.bapp.Bapp;
import dev.bapp.CostSync;
import dev.bapp.RoleLifecycle;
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
    private final Map<Kind, RecipeType<Entry>> types = new EnumMap<>(Kind.class);
    private final RecipeType<BondTesterGuide> bondTesterType =
            RecipeType.create(Bapp.ID, "bond_test", BondTesterGuide.class);
    private List<Entry> registered = List.of();
    private final Set<Entry> indexed = new HashSet<>();

    public PlushJeiPlugin() {
        for (var kind : Kind.values()) {
            types.put(kind, RecipeType.create(Bapp.ID, kind.id, Entry.class));
        }
    }

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID, "sewing_station");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        var gui = registration.getJeiHelpers().getGuiHelper();
        types.forEach(
                (kind, type) -> {
                    Item icon =
                            switch (kind) {
                                case SEW -> Bapp.MACHINE.get();
                                case UPGRADE -> Items.AMETHYST_SHARD;
                                case CHARGE -> Items.TOTEM_OF_UNDYING;
                            };
                    registration.addRecipeCategories(
                            new SewingCategory(
                                    type, gui.createDrawableItemStack(new ItemStack(icon))));
                });
        registration.addRecipeCategories(
                new BondTesterCategory(
                        bondTesterType,
                        gui.createDrawableItemStack(new ItemStack(Bapp.BOND_PLUS.get()))));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        registered = Kind.SEW.entries();
        indexed.clear();
        indexed.addAll(registered);
        types.forEach(
                (kind, type) ->
                        registration.addRecipes(
                                type, kind == Kind.SEW ? registered : kind.entries()));
        registration.addRecipes(bondTesterType, BondTesterCategory.entries());
    }

    @Override
    public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        var archived =
                Bapp.PLUSHIES.entrySet().stream()
                        .filter(e -> !RoleLifecycle.active(e.getKey()))
                        .map(e -> new ItemStack(e.getValue().get()))
                        .toList();
        if (!archived.isEmpty()) {
            runtime.getIngredientManager()
                    .removeIngredientsAtRuntime(
                            mezz.jei.api.constants.VanillaTypes.ITEM_STACK, archived);
        }
        CostSync.refreshViewer =
                () -> {
                    var manager = runtime.getRecipeManager();
                    var type = types.get(Kind.SEW);
                    var next = Kind.SEW.entries();
                    if (next.equals(registered)) {
                        return;
                    }
                    var old = new HashSet<>(registered);
                    var changed = next.stream().filter(entry -> !old.contains(entry)).toList();
                    old.removeAll(next);
                    manager.hideRecipes(type, old);
                    manager.unhideRecipes(
                            type, changed.stream().filter(indexed::contains).toList());
                    var fresh = changed.stream().filter(indexed::add).toList();
                    if (!fresh.isEmpty()) {
                        manager.addRecipes(type, fresh);
                    }
                    registered = next;
                };
        CostSync.refreshViewer.run();
    }

    @Override
    public void onRuntimeUnavailable() {
        CostSync.refreshViewer = () -> {};
        indexed.clear();
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        registration.addRecipeCatalyst(
                Bapp.MACHINE.get(), types.values().toArray(RecipeType<?>[]::new));
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        registration.addRecipeClickArea(
                SewingScreen.class, 6, 1, 262, 18, types.values().toArray(RecipeType<?>[]::new));
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        if (!JeiFeatures.SUPPORTED) {
            return;
        }
        for (var type : types.values()) {
            registration.addRecipeTransferHandler(
                    new SewingTransfer(type, registration.getTransferHelper()), type);
        }
    }
}
