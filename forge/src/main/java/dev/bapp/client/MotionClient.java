package dev.bapp.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bapp.ActionWheel;
import dev.bapp.core.Dance;
import dev.bapp.core.MusicWheel;
import dev.bapp.core.Press;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;

public final class MotionClient {
    private static final boolean VANILLA =
            Stream.of("iris", "sodium", "embeddium", "oculus", "rubidium")
                    .noneMatch(ModList.get()::isLoaded);

    public static boolean idle(
            Dance clock,
            Press press,
            long tick,
            BakedModel model,
            PoseStack pose,
            VertexConsumer buffer,
            int light,
            int overlay) {
        if (!VANILLA
                || !IdleQuads.settled(clock, press, tick)
                || model.getClass() != SimpleBakedModel.class
                || buffer.getClass() != BufferBuilder.class) {
            return false;
        }
        IdleQuads.draw(
                (SimpleBakedModel) model, pose.last(), (BufferBuilder) buffer, light, overlay);
        return true;
    }

    public static void init(IEventBus bus) {
        bus.addListener(PlushMaterials::register);
        bus.addListener(
                (RegisterClientReloadListenersEvent event) ->
                        event.registerReloadListener(
                                (ResourceManagerReloadListener) manager -> MotionModels.reload()));
        ActionWheel.display =
                offer -> Minecraft.getInstance().setScreen(new ActionWheelScreen(offer));
    }

    @FunctionalInterface
    public interface LayerRenderer {
        void draw(
                Minecraft mc,
                BakedModel model,
                PoseStack pose,
                VertexConsumer buffer,
                int light,
                int overlay,
                float angle);
    }

    public static void layers(
            ResourceLocation id,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay,
            float angle,
            LayerRenderer renderer) {
        var mc = Minecraft.getInstance();
        var manager = mc.getModelManager();
        for (var layer : PlushMaterials.layers(id)) {
            var model = manager.getModel(layer.model());
            if (model == manager.getMissingModel()) {
                continue;
            }
            var buffer =
                    buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
            renderer.draw(mc, model, poses, buffer, light, overlay, angle);
        }
    }

    public static boolean compatible(String role, MusicWheel.Action action) {
        return MotionModels.compatible(role, action);
    }

    public static boolean animate(
            String role,
            MusicWheel.Action action,
            double time,
            PoseStack poses,
            VertexConsumer buffer,
            int light,
            int overlay) {
        MotionModels.transform(poses, MotionModels.sample(action.clip().root(), time));
        if (!action.clip().hasParts()) {
            return false;
        }
        MotionModels.draw(role, action, time, poses, buffer, light, overlay);
        return true;
    }
}
