package dev.bapp;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.LevelResource;

public final class Bapp implements ModInitializer {
    public static final String ID = "blue_archive_plushies_plus";
    static final Map<String, PlushItem> PLUSHIES = new LinkedHashMap<>();
    static final int MAX_DESIGNS = 1000, MAX_ID_LENGTH = 128;

    // Unsupported rule types are rejected at catalogue load.
    static boolean pinned(PlushEntity doll) {
        return doll.pinned();
    }

    static boolean bondAtLeast(Player p, ItemStack stack, int level) {
        return PartnerLife.level(p, stack) >= level && PartnerLife.owned(p, stack);
    }

    static final SewingStation STATION =
            new SewingStation() {
                @Override
                protected MenuProvider menu(ContainerLevelAccess access) {
                    return SewingMenu.provider(getName(), access);
                }
            };
    static final SimpleParticleType NOTE = FabricParticleTypes.simple();
    static final SimpleParticleType STAR = FabricParticleTypes.simple();
    static final Item TABLET = new TabletItem();
    public static final Map<String, Integer> COLORS = new LinkedHashMap<>();
    static final Item BOND_PLUS = new BondTester(true);
    static final Item BOND_MINUS = new BondTester(false);
    static final Item PIN = new PosePin();
    static final Item ACTION_CONTROLLER = new ActionController();
    static final Item GIFT = new Item(new Item.Properties());
    static final Item PATTERN = new Item(new Item.Properties());
    static MenuType<SewingMenu> menu;
    static BlockEntityType<PlushEntity> type;
    static JsonObject rules;

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    private static JsonObject read(String name) throws IOException {
        try (var input = Bapp.class.getResourceAsStream("/bapp/" + name + ".json");
                var reader =
                        new InputStreamReader(
                                Objects.requireNonNull(input), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static void checkWorld(Path data) {
        FabricLedger.preflight(data);
        if (!Files.notExists(data.resolve(ID + "_companions.dat"))
                || !Files.notExists(data.resolve(ID + "_journal"))) {
            throw new IllegalStateException(
                    "BAPP Fabric cannot read NeoForge companion data. Use a new test world.");
        }
    }

    @Override
    public void onInitialize() {
        PartnerSettings.load();
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("note"), NOTE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("star"), STAR);
        PayloadTypeRegistry.playS2C().register(RescueBurst.TYPE, RescueBurst.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(
                server -> FabricLedger.get(server.overworld()));
        PlayerBlockBreakEvents.BEFORE.register(
                (level, p, pos, state, entity) -> {
                    if (!(state.getBlock() instanceof PlushBlock)) {
                        return true;
                    }
                    if (!(entity instanceof PlushEntity doll) || !doll.readable()) {
                        return false;
                    }
                    return doll.validPlacement()
                            && (doll.standard()
                                    || !p.isCreative() && PartnerSettings.allowed(p, doll.copy()));
                });
        ServerLifecycleEvents.SERVER_STARTING.register(
                server -> checkWorld(server.getWorldPath(LevelResource.ROOT).resolve("data")));
        try {
            rules = read("variant_unlocks");
            read("colors")
                    .entrySet()
                    .forEach(
                            e ->
                                    COLORS.put(
                                            e.getKey(),
                                            Integer.parseInt(e.getValue().getAsString(), 16)));
            for (String role : RoleLifecycle.load(read("plushies").keySet())) {
                var block = Registry.register(BuiltInRegistries.BLOCK, id(role), new PlushBlock());
                PLUSHIES.put(
                        role,
                        Registry.register(BuiltInRegistries.ITEM, id(role), new PlushItem(block)));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        var blocks = PLUSHIES.values().stream().map(BlockItem::getBlock).toArray(PlushBlock[]::new);
        type =
                Registry.register(
                        BuiltInRegistries.BLOCK_ENTITY_TYPE,
                        id("plush"),
                        FabricBlockEntityTypeBuilder.create(PlushEntity::new, blocks).build());
        Registry.register(BuiltInRegistries.BLOCK, id("sewing_station"), STATION);
        Registry.register(
                BuiltInRegistries.ITEM,
                id("sewing_station"),
                new BlockItem(STATION, new Item.Properties()));
        Registry.register(BuiltInRegistries.ITEM, id("blank_pattern"), PATTERN);
        Registry.register(BuiltInRegistries.ITEM, id("bond_test_plus"), BOND_PLUS);
        Registry.register(BuiltInRegistries.ITEM, id("bond_test_minus"), BOND_MINUS);
        menu =
                Registry.register(
                        BuiltInRegistries.MENU,
                        id("sewing_station"),
                        new ExtendedScreenHandlerType<>(SewingMenu::new, SewingMenu.CODEC));
        SewingMenu.init();
        FrameGuard.init();
        PartnerLocator.init();
        PartnerLife.init();
        PartnerBuffs.init();
        PartnerRescue.init();
        PartnerRecovery.init();
        Registry.register(BuiltInRegistries.ITEM, id("gift_box"), GIFT);
        Registry.register(BuiltInRegistries.ITEM, id("schale_tablet"), TABLET);
        TabletNetwork.init();
        PressIntent.init();
        VoiceCue.register();
        PayloadTypeRegistry.playS2C().register(Marker.TYPE, Marker.CODEC);
        ExternalMusic.register(FabricLoader.getInstance()::isModLoaded);
        Registry.register(BuiltInRegistries.ITEM, id("action_controller"), ACTION_CONTROLLER);
        Motions.catalogue();
        Registry.register(BuiltInRegistries.ITEM, id("pose_pin"), PIN);
        ActionWheel.register();
        PartnerCommands.init();
        try {
            Patterns.init(read("buffs"));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        Registry.register(
                BuiltInRegistries.CREATIVE_MODE_TAB,
                id("plushies"),
                FabricItemGroup.builder()
                        .title(Component.translatable(ID + ".title"))
                        .icon(
                                () ->
                                        PLUSHIES.get(RoleLifecycle.designs().getFirst())
                                                .getDefaultInstance())
                        .displayItems(
                                (params, out) -> {
                                    out.accept(STATION);
                                    out.accept(PATTERN);
                                    out.accept(GIFT);
                                    out.accept(TABLET);
                                    out.accept(ACTION_CONTROLLER);
                                    out.accept(PIN);
                                    out.accept(BOND_PLUS);
                                    out.accept(BOND_MINUS);
                                    RoleLifecycle.designs()
                                            .forEach(role -> out.accept(PLUSHIES.get(role)));
                                })
                        .build());
    }
}
