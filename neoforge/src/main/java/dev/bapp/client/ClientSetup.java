package dev.bapp.client;

import dev.bapp.ActionWheel;
import dev.bapp.Bapp;
import dev.bapp.CompanionLocate;
import dev.bapp.CompanionNotice;
import dev.bapp.CostSync;
import dev.bapp.PartnerDelete;
import dev.bapp.PlushEntity;
import dev.bapp.PlushItem;
import dev.bapp.TabletItem;
import dev.bapp.core.Squeeze;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Bapp.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    private static final Map<ItemStack, Motion> ACTIVE = new IdentityHashMap<>();
    private static final Random RANDOM = new Random();

    private static final class Motion {
        final Squeeze.Kind kind =
                Feedback.SIDE.get() ? Squeeze.choose(RANDOM.nextInt(4)) : Squeeze.Kind.PRESS;
        final long start;
        long last;

        Motion(long tick) {
            start = last = tick;
        }
    }

    private static long tick;

    public ClientSetup(IEventBus bus, ModContainer container) {
        Feedback.init(container);
        NeoForge.EVENT_BUS.addListener(AmbientVoices::finished);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (ClientPlayerNetworkEvent.LoggingOut e) -> {
                    CostSync.disconnect();
                    HudNotice.clear();
                    LocateClient.clear();
                    ACTIVE.clear();
                });
        bus.addListener(
                (RegisterParticleProvidersEvent e) -> {
                    e.registerSpriteSet(
                            Bapp.NOTE.get(),
                            sprites ->
                                    (type, level, x, y, z, vx, vy, vz) ->
                                            new AccentParticle(
                                                    level,
                                                    x,
                                                    y,
                                                    z,
                                                    vx,
                                                    vy,
                                                    vz,
                                                    sprites,
                                                    false,
                                                    Feedback.SIZE.get().floatValue()));
                    e.registerSpriteSet(
                            Bapp.STAR.get(),
                            sprites ->
                                    (type, level, x, y, z, vx, vy, vz) ->
                                            new AccentParticle(
                                                    level,
                                                    x,
                                                    y,
                                                    z,
                                                    vx,
                                                    vy,
                                                    vz,
                                                    sprites,
                                                    true,
                                                    Feedback.SIZE.get().floatValue()));
                });
        container.registerExtensionPoint(
                IConfigScreenFactory.class,
                (mc, parent) -> new ConfigurationScreen(container, parent));
        TabletItem.Progress.receive = TabletPlatform::open;
        CompanionNotice.receive = HudNotice::receive;
        CompanionLocate.receive = LocateClient::receive;
        PartnerDelete.receive = TabletPlatform::reply;
        ActionWheel.receive =
                packet -> {
                    var mc = Minecraft.getInstance();
                    if (mc.screen == null
                            && mc.player != null
                            && mc.player.isAlive()
                            && mc.player.getMainHandItem().is(Bapp.ACTION_CONTROLLER.get())) {
                        mc.setScreen(new ActionWheelScreen(packet));
                    }
                };
        bus.addListener(
                (RegisterMenuScreensEvent e) -> e.register(Bapp.SEWING.get(), SewingScreen::new));
        bus.addListener(
                (RegisterClientReloadListenersEvent e) ->
                        e.registerReloadListener((ResourceManagerReloadListener) Feedback::reload));
        bus.addListener(
                (RegisterClientReloadListenersEvent e) ->
                        e.registerReloadListener(
                                (ResourceManagerReloadListener) manager -> MotionModels.reload()));
        bus.addListener(ClientSetup::items);
        bus.addListener(PlushMaterials::register);
        bus.addListener(ClientSetup::blocks);
        NeoForge.EVENT_BUS.addListener(ClientSetup::update);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlushRenderer::inFrame);
        NeoForge.EVENT_BUS.addListener(HudNotice::render);
        NeoForge.EVENT_BUS.addListener(
                (RenderGuiEvent.Post event) -> VoiceCaptions.render(event.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(LocateClient::renderHud);
        NeoForge.EVENT_BUS.addListener(LocateClient::renderSlots);
        NeoForge.EVENT_BUS.addListener(LocateOutline::render);
    }

    static void items(RegisterClientExtensionsEvent event) {
        var extension =
                new IClientItemExtensions() {
                    private PlushRenderer renderer;

                    @Override
                    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        if (renderer == null) {
                            renderer = new PlushRenderer(Minecraft.getInstance());
                        }
                        return renderer;
                    }
                };
        Bapp.PLUSHIES.values().forEach(item -> event.registerItem(extension, item.get()));
    }

    static void blocks(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                Bapp.TYPE.get(),
                context ->
                        new BlockEntityRenderer<PlushEntity>() {
                            @Override
                            public int getViewDistance() {
                                return Feedback.RANGE.get();
                            }

                            @Override
                            public void render(
                                    PlushEntity entity,
                                    float partial,
                                    com.mojang.blaze3d.vertex.PoseStack pose,
                                    MultiBufferSource buffers,
                                    int light,
                                    int overlay) {
                                PlushRenderer.placed(
                                        entity, partial, pose, buffers, light, overlay);
                            }
                        });
    }

    // Track the exact stack, never the item id: two equal plushies must move independently.
    static void update(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        PressInput.tick(mc);
        LocateClient.tick(mc);
        Feedback.tick(mc);
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        tick++;
        ACTIVE.values().removeIf(m -> tick - m.last > 31);
        for (var player : mc.level.players()) {
            ItemStack stack = player.getUseItem();
            if (!player.isUsingItem() || !(stack.getItem() instanceof PlushItem)) {
                continue;
            }
            Motion m = ACTIVE.get(stack);
            if (m == null || m.last < tick - 1) {
                ACTIVE.put(stack, new Motion(tick));
            } else {
                m.last = tick;
            }
        }
    }

    static Squeeze.Pose pose(ItemStack stack) {
        Motion m = ACTIVE.get(stack);
        if (m == null) {
            return Squeeze.REST;
        }
        double now = tick + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return Squeeze.sample(
                m.kind, (Math.min(now, m.last + 1) - m.start) / 20, (now - m.last - 1) / 20);
    }
}
