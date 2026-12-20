package dev.bapp.client;

import dev.bapp.Bapp;
import dev.bapp.HandbookItem;
import dev.bapp.PlushItem;
import dev.bapp.core.Squeeze;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Bapp.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    private static final Map<ItemStack, Motion> ACTIVE = new IdentityHashMap<>();
    private static final Random RANDOM = new Random();
    private static final class Motion {
        final Squeeze.Kind kind = Squeeze.choose(RANDOM.nextInt(4));
        final long start;
        long last;
        Motion(long tick) { start = last = tick; }
    }
    private static long tick;

    public ClientSetup(IEventBus bus, net.neoforged.fml.ModContainer container) {
        Feedback.init(container);
        HandbookItem.Progress.receive = data -> Minecraft.getInstance().setScreen(new HandbookScreen(data));
        bus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) ->
                e.register(Bapp.SEWING.get(),SewingScreen::new));
        bus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)Feedback::reload));
        bus.addListener(ClientSetup::items);
        bus.addListener(PlushMaterials::register);
        bus.addListener(ClientSetup::blocks);
        NeoForge.EVENT_BUS.addListener(ClientSetup::update);
    }
    static void items(RegisterClientExtensionsEvent event) {
        var extension = new IClientItemExtensions() {
            private PlushRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new PlushRenderer(Minecraft.getInstance());
                return renderer;
            }
        };
        Bapp.PLUSHIES.values().forEach(item -> event.registerItem(extension, item.get()));
    }
    static void blocks(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Bapp.TYPE.get(), context -> PlushRenderer::placed);
    }

    // Track the exact stack, never the item id: two equal plushies must move independently.
    static void update(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        PressInput.tick(mc);
        Feedback.tick(mc);
        if (mc.level == null) { ACTIVE.clear(); return; }
        if (mc.isPaused()) return;
        tick++;
        ACTIVE.values().removeIf(m -> tick - m.last > 31);
        for (var player : mc.level.players()) {
            ItemStack stack = player.getUseItem();
            if (!player.isUsingItem() || !(stack.getItem() instanceof PlushItem)) continue;
            Motion m = ACTIVE.get(stack);
            if (m == null || m.last < tick - 1) ACTIVE.put(stack, new Motion(tick));
            else m.last = tick;
        }
    }

    static Squeeze.Pose pose(ItemStack stack) {
        Motion m = ACTIVE.get(stack);
        if (m == null) return Squeeze.REST;
        double now = tick + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return Squeeze.sample(m.kind,(Math.min(now, m.last+1)-m.start)/20, (now-m.last-1)/20);
    }
}
