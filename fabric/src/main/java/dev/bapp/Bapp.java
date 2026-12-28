package dev.bapp;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.nio.file.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.storage.LevelResource;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class Bapp implements ModInitializer {
    static final String ID="blue_archive_plushies_plus";
    static final Map<String,PlushItem> PLUSHIES=new LinkedHashMap<>();
    static final SewingStation STATION=new SewingStation();
    static final Item PATTERN=new Item(new Item.Properties());
    static MenuType<SewingMenu> menu;
    static BlockEntityType<PlushEntity> type;
    static JsonObject rules;

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID,path); }

    private static JsonObject read(String name) throws IOException {
        try(var input=Bapp.class.getResourceAsStream("/bapp/"+name+".json");
            var reader=new InputStreamReader(Objects.requireNonNull(input),StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static void checkWorld(Path data) {
        // The experimental port cannot take custody of numbered companions.
        if(!Files.notExists(data.resolve(ID+"_companions.dat")) || !Files.notExists(data.resolve(ID+"_journal")))
            throw new IllegalStateException("BAPP Fabric cannot read NeoForge companion data. Use a new test world.");
    }

    @Override public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server->
                checkWorld(server.getWorldPath(LevelResource.ROOT).resolve("data")));
        try {
            rules=read("variant_unlocks").getAsJsonObject("rules");
            for(String role:RoleLifecycle.load(read("plushies").keySet())) {
                var block=Registry.register(BuiltInRegistries.BLOCK,id(role),new PlushBlock());
                PLUSHIES.put(role,Registry.register(BuiltInRegistries.ITEM,id(role),new PlushItem(block)));
            }
        } catch(IOException ex) { throw new UncheckedIOException(ex); }
        var blocks=PLUSHIES.values().stream().map(BlockItem::getBlock).toArray(PlushBlock[]::new);
        type=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("plush"),
                FabricBlockEntityTypeBuilder.create(PlushEntity::new,blocks).build());
        Registry.register(BuiltInRegistries.BLOCK,id("sewing_station"),STATION);
        Registry.register(BuiltInRegistries.ITEM,id("sewing_station"),new BlockItem(STATION,new Item.Properties()));
        Registry.register(BuiltInRegistries.ITEM,id("blank_pattern"),PATTERN);
        menu=Registry.register(BuiltInRegistries.MENU,id("sewing_station"),
                new MenuType<>(SewingMenu::new,FeatureFlags.VANILLA_SET));
        SewingMenu.init();
        try { Patterns.init(read("buffs")); } catch(IOException ex) { throw new UncheckedIOException(ex); }
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,id("plushies"),FabricItemGroup.builder()
                .title(Component.translatable(ID+".title"))
                .icon(()->PLUSHIES.get(RoleLifecycle.designs().getFirst()).getDefaultInstance())
                .displayItems((params,out)->{
                    out.accept(STATION);
                    out.accept(PATTERN);
                    RoleLifecycle.designs().forEach(role->out.accept(PLUSHIES.get(role)));
                }).build());
    }
}
