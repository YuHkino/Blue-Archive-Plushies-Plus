package dev.bapp;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Isolated registration slice. No companion ledger or client UI in this build. */
@Mod(Bapp.ID)
public final class Bapp {
    public static final String ID = "blue_archive_plushies_plus";

    public Bapp(FMLJavaModLoadingContext context) {
        var blocks = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
        var items = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
        var hina =
                blocks.register(
                        "hina",
                        () ->
                                new Block(
                                        BlockBehaviour.Properties.of()
                                                .noOcclusion()
                                                .strength(0.5f)));
        items.register("hina", () -> new BlockItem(hina.get(), new Item.Properties()));
        items.register("schale_tablet", () -> new Item(new Item.Properties().stacksTo(1)));
        var bus = context.getModEventBus();
        blocks.register(bus);
        items.register(bus);
    }
}
