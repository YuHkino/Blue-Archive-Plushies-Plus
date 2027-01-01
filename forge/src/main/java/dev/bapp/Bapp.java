package dev.bapp;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Forge entry point for plushies, sewing and companion services. */
@Mod(Bapp.ID)
public final class Bapp {
    public static final String ID = "blue_archive_plushies_plus";

    static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final int MAX_DESIGNS = 1000, MAX_ID_LENGTH = 128;
    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    static final RegistryObject<MenuType<SewingMenu>> MENU =
            MENUS.register("sewing_station", () -> IForgeMenuType.create(SewingMenu::client));
    static final RegistryObject<SewingStation> STATION =
            BLOCKS.register("sewing_station", SewingWorkbench::new);
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    static final RegistryObject<SimpleParticleType> NOTE =
            PARTICLES.register("note", () -> new SimpleParticleType(false) {});
    static final RegistryObject<SimpleParticleType> STAR =
            PARTICLES.register("star", () -> new SimpleParticleType(false) {});

    // Append new tools after the dev.5 catalogue to preserve its registry order.
    private static final DeferredRegister<Item> TOOLS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final RegistryObject<ActionController> ACTION_CONTROLLER =
            TOOLS.register("action_controller", ActionController::new);
    static final RegistryObject<PosePin> PIN = TOOLS.register("pose_pin", PosePin::new);
    static final RegistryObject<TabletItem> TABLET =
            ITEMS.register("schale_tablet", TabletItem::new);
    static final RegistryObject<Item> GIFT =
            ITEMS.register("gift_box", () -> new Item(new Item.Properties()));
    static final RegistryObject<Item> PATTERN =
            ITEMS.register("blank_pattern", () -> new Item(new Item.Properties()));
    static final Map<String, RegistryObject<PlushItem>> PLUSHIES = new LinkedHashMap<>();

    static String role(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static final Map<String, RegistryObject<PlushBlock>> DESIGNS = new LinkedHashMap<>();
    static final RegistryObject<BlockEntityType<PlushEntity>> PLUSH =
            ENTITIES.register(
                    "plush",
                    () ->
                            BlockEntityType.Builder.of(
                                            PlushEntity::new,
                                            DESIGNS.values().stream()
                                                    .map(RegistryObject::get)
                                                    .toArray(Block[]::new))
                                    .build(null));

    public static final Map<String, Integer> COLORS = new LinkedHashMap<>();

    private static Set<String> catalogue() {
        try (var input = Bapp.class.getResourceAsStream("/bapp/plushies.json");
                var colors = Bapp.class.getResourceAsStream("/bapp/colors.json")) {
            var catalogue = RoleLifecycle.load(StudentCatalog.read(input).keySet());
            var palette = StudentCatalog.read(colors);
            for (var role : catalogue) {
                COLORS.put(role, Integer.parseInt(palette.get(role).getAsString(), 16));
            }
            return catalogue;
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read BAPP catalogue", error);
        }
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    static boolean pinned(PlushEntity doll) {
        return doll != null && doll.pinned();
    }

    static boolean bondAtLeast(Player player, ItemStack stack, int threshold) {
        return PartnerLife.owned(player, stack) && PartnerLife.level(player, stack) >= threshold;
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(
                () -> {
                    Motions.catalogue();
                    Music.registerOptional();
                    PartnerBuffs.init();
                    VariantUnlocks.load();
                    var bus = MinecraftForge.EVENT_BUS;
                    UnlockSignals.register(bus);
                    bus.addListener(VariantUnlocks::explosion);
                    bus.addListener(Music::event);
                    bus.addListener(Music::tick);
                    bus.addListener(
                            (TickEvent.PlayerTickEvent.Post tick) -> {
                                if (!tick.player.level().isClientSide) {
                                    VariantUnlocks.tick(tick.player);
                                }
                            });
                });
    }

    public Bapp(FMLJavaModLoadingContext context) {
        for (String id : catalogue()) {
            var block = BLOCKS.register(id, PlushBlock::new);
            DESIGNS.put(id, block);
            PLUSHIES.put(id, ITEMS.register(id, () -> new PlushItem(block.get())));
        }
        var tab = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
        tab.register(
                "plushies",
                () ->
                        CreativeModeTab.builder()
                                .title(Component.translatable(ID + ".title"))
                                .icon(
                                        () ->
                                                new ItemStack(
                                                        DESIGNS.get(
                                                                        RoleLifecycle.designs()
                                                                                .getFirst())
                                                                .get()))
                                .displayItems(
                                        (parameters, output) -> {
                                            output.accept(STATION.get());
                                            output.accept(PATTERN.get());
                                            output.accept(GIFT.get());
                                            output.accept(TABLET.get());
                                            output.accept(ACTION_CONTROLLER.get());
                                            output.accept(PIN.get());
                                            for (String id : RoleLifecycle.designs()) {
                                                output.accept(DESIGNS.get(id).get());
                                            }
                                        })
                                .build());
        ITEMS.register("sewing_station", () -> new BlockItem(STATION.get(), new Item.Properties()));
        var bus = context.getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TOOLS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        PARTICLES.register(bus);
        PlushBurst.register();
        VoiceCue.register();
        PartnerSettings.load();
        PartnerEvents.register();
        SewingMenu.register();
        bus.addListener(Bapp::commonSetup);
        tab.register(bus);
        PlushPress.register();
        TabletNetwork.init();
        ActionWheel.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            PlushClient.register(bus);
            TabletPlatform.register(bus);
        }
    }
}
