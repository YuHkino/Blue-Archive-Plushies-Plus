package dev.bapp.probe;

import net.minecraft.world.item.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod("bapp_probe")
public final class ForgeProbe {
    public ForgeProbe(FMLJavaModLoadingContext context) {
        var blocks = DeferredRegister.create(ForgeRegistries.BLOCKS, DollProbe.ID);
        var items = DeferredRegister.create(ForgeRegistries.ITEMS, DollProbe.ID);
        var block = blocks.register("hina", DollProbe::new);
        items.register("hina", () -> new BlockItem(block.get(), new Item.Properties()));
        blocks.register(context.getModEventBus());
        items.register(context.getModEventBus());
    }
}
