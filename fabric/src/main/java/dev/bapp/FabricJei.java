package dev.bapp;

import dev.bapp.client.jei.JeiFeatures;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.transfer.*;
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
    private static final RecipeType<StationService> UPGRADE=RecipeType.create(Bapp.ID,"upgrade",StationService.class);
    private static final RecipeType<StationService> CHARGE=RecipeType.create(Bapp.ID,"charge",StationService.class);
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
        var gui=registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new Category(icon),
                new ServiceCategory(UPGRADE,gui.createDrawableItemStack(new ItemStack(Items.AMETHYST_SHARD))),
                new ServiceCategory(CHARGE,gui.createDrawableItemStack(new ItemStack(Items.TOTEM_OF_UNDYING))));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registered=entries();
        indexed.clear();
        indexed.addAll(registered);
        registration.addRecipes(SEW,registered);
        registration.addRecipes(UPGRADE,StationService.buffs());
        registration.addRecipes(CHARGE,List.of(StationService.CHARGE));
        var dolls=RoleLifecycle.designs().stream().map(id->new ItemStack(Bapp.PLUSHIES.get(id))).toList();
        registration.addIngredientInfo(dolls,mezz.jei.api.constants.VanillaTypes.ITEM_STACK,
                PartnerCommands.text("fabric.upgrade"),PartnerCommands.text("viewer.guardian"));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registration.addRecipeCatalyst(Bapp.STATION.asItem(),SEW,UPGRADE,CHARGE);
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        var helper=registration.getTransferHelper();
        registration.addRecipeTransferHandler(new Transfer(helper),SEW);
        for(var type:List.of(UPGRADE,CHARGE))
            registration.addRecipeTransferHandler(new ServiceTransfer(type,helper),type);
    }
    private record Transfer(IRecipeTransferHandlerHelper helper) implements IRecipeTransferHandler<SewingMenu,Entry> {
        @Override public Class<? extends SewingMenu> getContainerClass() { return SewingMenu.class; }
        @Override public Optional<net.minecraft.world.inventory.MenuType<SewingMenu>> getMenuType() { return Optional.of(Bapp.menu); }
        @Override public RecipeType<Entry> getRecipeType() { return SEW; }
        @Override public IRecipeTransferError transferRecipe(SewingMenu menu,Entry recipe,IRecipeSlotsView slots,
                net.minecraft.world.entity.player.Player player,boolean max,boolean transfer) {
            if(player.containerMenu!=menu || player.isSpectator()) return helper.createInternalError();
            if(!menu.getCarried().isEmpty()) return helper.createUserErrorWithTooltip(PartnerCommands.text("viewer.cursor"));
            int index=menu.transferIndex(recipe.role,recipe.cost);
            if(index<0) return helper.createUserErrorWithTooltip(PartnerCommands.text("fabric.preview"));
            if(transfer) { menu.servicePreview=null; menu.preview=index; }
            return null;
        }
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if(!JeiFeatures.SUPPORTED) return;
        registration.addRecipeClickArea(SewingScreen.class,6,1,160,16,SEW,UPGRADE,CHARGE);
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

    private record ServiceTransfer(RecipeType<StationService> type,IRecipeTransferHandlerHelper helper)
            implements IRecipeTransferHandler<SewingMenu,StationService> {
        @Override public Class<? extends SewingMenu> getContainerClass() { return SewingMenu.class; }
        @Override public Optional<net.minecraft.world.inventory.MenuType<SewingMenu>> getMenuType() { return Optional.of(Bapp.menu); }
        @Override public RecipeType<StationService> getRecipeType() { return type; }
        @Override public IRecipeTransferError transferRecipe(SewingMenu menu,StationService recipe,IRecipeSlotsView slots,
                net.minecraft.world.entity.player.Player player,boolean max,boolean transfer) {
            if(player.containerMenu!=menu || player.isSpectator()) return helper.createInternalError();
            if(!menu.getCarried().isEmpty()) return helper.createUserErrorWithTooltip(PartnerCommands.text("viewer.cursor"));
            String error=recipe.error(player);
            if(error!=null) return helper.createUserErrorWithTooltip(PartnerCommands.text(error));
            if(transfer) { menu.preview=-1; menu.servicePreview=recipe; }
            return null;
        }
    }

    private record ServiceCategory(RecipeType<StationService> type,IDrawable icon) implements IRecipeCategory<StationService> {
        @Override public RecipeType<StationService> getRecipeType() { return type; }
        @Override public Component getTitle() { return PartnerCommands.text(type==CHARGE?"viewer.charge":"viewer.upgrade"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 156; }
        @Override public int getHeight() { return 85; }
        @Override public ResourceLocation getRegistryName(StationService entry) { return Bapp.id(entry.path()); }
        @Override public void setRecipe(IRecipeLayoutBuilder layout,StationService entry,IFocusGroup focuses) {
            layout.addInputSlot(10,7).setStandardSlotBackground().addItemStacks(entry.inputs());
            int x=entry.charge()?54:38;
            for(var material:entry.materials()) {
                layout.addInputSlot(x,7).setStandardSlotBackground().addItemStack(material);
                x+=27;
            }
            layout.addOutputSlot(122,7).setOutputSlotBackground().addItemStacks(entry.outputs());
        }
        @Override public void draw(StationService entry,IRecipeSlotsView slots,GuiGraphics g,double x,double y) {
            background(g);
            g.drawWordWrap(Minecraft.getInstance().font,entry.hint().copy().append(" ").append(PartnerCommands.text("fabric.offhand")),
                    5,36,146,0xff16334d);
        }
    }
    private static void background(GuiGraphics g) {
        g.fill(88,14,108,16,0xff17679b);
        for(int i=0;i<5;i++) g.fill(104+i,10+i,106+i,20-i,0xff17679b);
        g.fill(1,32,155,84,0xffe5f4fc);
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
            background(g);
            var hint=Patterns.special(entry.role)?Patterns.hint(entry.role):PartnerCommands.text("viewer.standard");
            g.drawWordWrap(Minecraft.getInstance().font,hint,5,36,146,0xff16334d);
        }
    }
}
