package dev.bapp.probe;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

public final class FabricProbe implements ModInitializer {
    @Override
    public void onInitialize() {
        var id = ResourceLocation.fromNamespaceAndPath(DollProbe.ID, "hina");
        var block = Registry.register(BuiltInRegistries.BLOCK, id, new DollProbe());
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
    }
}
