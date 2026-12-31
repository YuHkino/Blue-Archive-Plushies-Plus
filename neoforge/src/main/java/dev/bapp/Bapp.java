package dev.bapp;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Bapp.ID)
public final class Bapp {
    static boolean pinned(PlushEntity doll) {
        return doll.pinned();
    }

    static boolean bondAtLeast(
            net.minecraft.world.entity.player.Player p,
            net.minecraft.world.item.ItemStack stack,
            int level) {
        return p.getUUID().equals(Companions.holder(stack))
                && Companions.id(stack) != null
                && Companions.registered(p, Companions.id(stack))
                && Companions.level(p, stack) >= level;
    }

    public static final int MAX_ID_LENGTH = 128, MAX_DESIGNS = 1000;
    public static final String ID = "blue_archive_plushies_plus";
    private static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final Supplier<net.minecraft.core.particles.SimpleParticleType> NOTE =
            PARTICLES.register(
                    "note", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    public static final Supplier<net.minecraft.core.particles.SimpleParticleType> STAR =
            PARTICLES.register(
                    "star", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ID);
    public static final Supplier<SewingStation> STATION =
            BLOCKS.register("sewing_station", SewingStation::new);
    public static final Supplier<BlockItem> MACHINE =
            ITEMS.register(
                    "sewing_station", () -> new BlockItem(STATION.get(), new Item.Properties()));
    public static final Supplier<Item> PATTERN =
            ITEMS.register("blank_pattern", () -> new Item(new Item.Properties()));
    public static final Supplier<Item> GIFT =
            ITEMS.register("gift_box", () -> new Item(new Item.Properties()));
    public static final Supplier<Item> PIN = ITEMS.register("pose_pin", PosePin::new);
    public static final Supplier<Item> TABLET = ITEMS.register("schale_tablet", TabletItem::new);
    public static final Supplier<Item> BOND_PLUS =
            ITEMS.register("bond_test_plus", () -> new BondTester(true));
    public static final Supplier<Item> BOND_MINUS =
            ITEMS.register("bond_test_minus", () -> new BondTester(false));
    public static final Supplier<Item> ACTION_CONTROLLER =
            ITEMS.register("action_controller", ActionController::new);
    public static final Supplier<net.minecraft.world.inventory.MenuType<SewingMenu>> SEWING =
            MENUS.register(
                    "sewing_station",
                    () ->
                            new net.minecraft.world.inventory.MenuType<>(
                                    SewingMenu::new,
                                    net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final List<Supplier<PlushBlock>> BLOCK_LIST = new ArrayList<>();
    public static final Map<String, Supplier<PlushItem>> PLUSHIES = new LinkedHashMap<>();
    public static final Map<String, Integer> COLORS = new LinkedHashMap<>();
    public static final Supplier<BlockEntityType<PlushEntity>> TYPE =
            ENTITIES.register(
                    "plush",
                    () ->
                            BlockEntityType.Builder.of(
                                            PlushEntity::new,
                                            BLOCK_LIST.stream()
                                                    .map(Supplier::get)
                                                    .toArray(Block[]::new))
                                    .build(null));

    public Bapp(IEventBus bus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER, CompanionEvents.SPEC);
        container.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.COMMON, CompanionEvents.DEBUG_SPEC);
        var events = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, FramePlacement::interact);
        events.addListener(FramePlacement::joined);
        events.addListener(FramePlacement::removed);
        events.addListener(FramePlacement::attack);
        events.addListener(CompanionTransit::tick);
        events.addListener(Music::event);
        events.addListener(CompanionEvents::tick);
        events.addListener(CompanionPresence::login);
        events.addListener(CompanionPresence::logout);
        events.addListener(ServiceDesk::joined);
        events.addListener(ServiceDesk::leave);
        events.addListener(ServiceDesk::picked);
        events.addListener(CustodyCommands::register);
        events.addListener(SaveFormat::preflight);
        events.addListener(StorageCommands::tick);
        events.addListener(StorageCommands::stop);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServiceDesk::pickup);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServiceDesk::breaking);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServiceDesk::expire);
        bus.addListener(TabletAction::register);
        bus.addListener(PartnerDelete::register);
        bus.addListener(CompanionLocate::register);
        bus.addListener(CostSync::register);
        events.addListener(CostSync::start);
        events.addListener(CostSync::stop);
        events.addListener(CostSync::sync);
        events.addListener(CompanionEvents::trade);
        events.addListener(CompanionEvents::craft);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, CompanionEvents::drops);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, CompanionEvents::bed);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, CompanionEvents::boss);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, CompanionEvents::tame);
        ExternalMusic.register(net.neoforged.fml.ModList.get()::isLoaded);
        events.addListener(Music::tick);
        events.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Rescue::dying);
        bus.addListener(Cue::register);
        bus.addListener(CompanionNotice::register);
        bus.addListener(RescueBurst::register);
        PARTICLES.register(bus);
        bus.addListener(TabletItem.Progress::register);
        bus.addListener(PressPacket::register);
        bus.addListener(ActionWheel::register);
        try (var stream =
                        Objects.requireNonNull(
                                Bapp.class.getResourceAsStream("/bapp/colors.json"));
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader)
                    .getAsJsonObject()
                    .entrySet()
                    .forEach(
                            e ->
                                    COLORS.put(
                                            e.getKey(),
                                            Integer.parseInt(e.getValue().getAsString(), 16)));
        } catch (IOException e) {
            throw new IllegalStateException("Unreadable theme colors", e);
        }
        try (var stream =
                        Objects.requireNonNull(
                                Bapp.class.getResourceAsStream("/bapp/plushies.json"));
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            for (String id :
                    RoleLifecycle.load(JsonParser.parseReader(reader).getAsJsonObject().keySet())) {
                COLORS.putIfAbsent(id, 0x78dafa);
                Supplier<PlushBlock> block = BLOCKS.register(id, () -> new PlushBlock());
                BLOCK_LIST.add(block);
                PLUSHIES.put(id, ITEMS.register(id, () -> new PlushItem(block.get())));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unreadable plush catalogue", e);
        }
        HeldBuffs.load();
        VariantUnlocks.load();
        events.addListener(VariantUnlocks::explosion);
        UnlockSignals.register(events);
        Motions.catalogue();
        events.addListener(HeldBuffs::tick);
        events.addListener(HeldBuffs::external);
        TABS.register(
                "plushies",
                () ->
                        CreativeModeTab.builder()
                                .title(Component.translatable(ID + ".title"))
                                .icon(
                                        () ->
                                                PLUSHIES.get(RoleLifecycle.designs().getFirst())
                                                        .get()
                                                        .getDefaultInstance())
                                .displayItems(
                                        (params, out) -> {
                                            out.accept(MACHINE.get());
                                            out.accept(PATTERN.get());
                                            out.accept(TABLET.get());
                                            out.accept(PIN.get());
                                            out.accept(GIFT.get());
                                            if (CompanionEvents.DEBUG_SPEC.isLoaded()
                                                    && CompanionEvents.DEBUG_BOND.get()) {
                                                out.accept(BOND_PLUS.get());
                                                out.accept(BOND_MINUS.get());
                                            }
                                            out.accept(ACTION_CONTROLLER.get());
                                            RoleLifecycle.designs()
                                                    .forEach(
                                                            id ->
                                                                    out.accept(
                                                                            PLUSHIES.get(id)
                                                                                    .get()));
                                        })
                                .build());
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
    }
}
