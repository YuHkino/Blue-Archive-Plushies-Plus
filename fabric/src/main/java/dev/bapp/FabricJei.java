package dev.bapp;

import dev.bapp.client.jei.JeiFeatures;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Only JEI discovers this class. The station consumes inventory directly, without transfer slots. */
@JeiPlugin
public final class FabricJei implements IModPlugin {
    record Entry(String role,SewingCosts.Cost cost) {}
    private static final RecipeType<Entry> SEW=RecipeType.create(Bapp.ID,"sew",Entry.class);
    private List<Entry> registered=List.of();
    private final Set<Entry> indexed=new HashSet<>();

    @Override public ResourceLocation getPluginUid() { return Bapp.id("sewing_station"); }
    private static List<Entry> entries() {
        var prices=Prices.current;
        if(prices==null) return List.of();
        return RoleLifecycle.designs().stream().map(role->new Entry(role,prices.forId(role))).toList();
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        var icon=registration.getJeiHelpers().getGuiHelper().createDrawableItemStack(new ItemStack(Bapp.STATION));
        registration.addRecipeCategories(new Category(icon));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registered=entries();
        indexed.clear();
        indexed.addAll(registered);
        registration.addRecipes(SEW,registered);
        var dolls=RoleLifecycle.designs().stream().map(id->new ItemStack(Bapp.PLUSHIES.get(id))).toList();
        registration.addIngredientInfo(dolls,mezz.jei.api.constants.VanillaTypes.ITEM_STACK,
                PartnerCommands.text("fabric.upgrade"),PartnerCommands.text("viewer.guardian"));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registration.addRecipeCatalyst(Bapp.STATION.asItem(),SEW);
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registration.addRecipeClickArea(SewingScreen.class,6,1,160,16,SEW);
    }
    @Override public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime) {
        if(!JeiFeatures.SUPPORTED) return;
        var archived=Bapp.PLUSHIES.entrySet().stream().filter(e->!RoleLifecycle.active(e.getKey()))
                .map(e->new ItemStack(e.getValue())).toList();
        if(!archived.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK,archived);
        Prices.refresh=()->{
            var manager=runtime.getRecipeManager();
            var next=entries();
            if(next.equals(registered)) return;
            var old=new HashSet<>(registered);
            var changed=next.stream().filter(entry->!old.contains(entry)).toList();
            old.removeAll(next);
            manager.hideRecipes(SEW,old);
            manager.unhideRecipes(SEW,changed.stream().filter(indexed::contains).toList());
            var fresh=changed.stream().filter(indexed::add).toList();
            if(!fresh.isEmpty()) manager.addRecipes(SEW,fresh);
            registered=next;
        };
        Prices.refresh.run();
    }
    @Override public void onRuntimeUnavailable() {
        Prices.refresh=()->{};
        indexed.clear();
    }

    private record Category(IDrawable icon) implements IRecipeCategory<Entry> {
        @Override public RecipeType<Entry> getRecipeType() { return SEW; }
        @Override public Component getTitle() { return PartnerCommands.text("viewer.sew"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 156; }
        @Override public int getHeight() { return 85; }
        @Override public ResourceLocation getRegistryName(Entry entry) { return Bapp.id("sew/"+entry.role); }
        @Override public void setRecipe(IRecipeLayoutBuilder layout,Entry entry,IFocusGroup focuses) {
            layout.addOutputSlot(122,7).setOutputSlotBackground().addItemStack(new ItemStack(Bapp.PLUSHIES.get(entry.role)));
            var hint=Patterns.special(entry.role)?Bapp.PLUSHIES.get(Patterns.student(entry.role)):Bapp.PATTERN;
            layout.addSlot(RecipeIngredientRole.CATALYST,10,7).setStandardSlotBackground().addItemStack(new ItemStack(hint))
                    .addRichTooltipCallback((slot,b)->b.add(PartnerCommands.text("viewer.once")));
            layout.addInputSlot(38,7).setStandardSlotBackground().addItemStacks(entry.cost.first().icons());
            layout.addInputSlot(65,7).setStandardSlotBackground().addItemStacks(entry.cost.second().icons());
        }
        @Override public void draw(Entry entry,IRecipeSlotsView slots,GuiGraphics g,double x,double y) {
            g.fill(88,14,108,16,0xff17679b);
            for(int i=0;i<5;i++) g.fill(104+i,10+i,106+i,20-i,0xff17679b);
            g.fill(1,32,155,84,0xffe5f4fc);
            var hint=Patterns.special(entry.role)?Patterns.hint(entry.role):PartnerCommands.text("viewer.standard");
            g.drawWordWrap(Minecraft.getInstance().font,hint,5,36,146,0xff16334d);
        }
    }
}
