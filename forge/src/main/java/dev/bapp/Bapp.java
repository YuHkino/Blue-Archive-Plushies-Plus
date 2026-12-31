package dev.bapp;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ordinary plushies only. No companion ledger or client UI in this build. */
@Mod(Bapp.ID)
public final class Bapp {
    public static final String ID = "blue_archive_plushies_plus";

    static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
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

    private static Set<String> catalogue() {
        try (var input = Bapp.class.getResourceAsStream("/bapp/plushies.json")) {
            return RoleLifecycle.load(StudentCatalog.read(input).keySet());
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read BAPP catalogue", error);
        }
    }

    public Bapp(FMLJavaModLoadingContext context) {
        for (String id : catalogue()) {
            var block = BLOCKS.register(id, PlushBlock::new);
            DESIGNS.put(id, block);
            ITEMS.register(id, () -> new PlushItem(block.get()));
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
                                            for (String id : RoleLifecycle.designs()) {
                                                output.accept(DESIGNS.get(id).get());
                                            }
                                        })
                                .build());
        ITEMS.register("schale_tablet", () -> new Item(new Item.Properties().stacksTo(1)));
        var bus = context.getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        tab.register(bus);
        PlushPress.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            PlushClient.register(bus);
        }
    }
}
