package dev.bapp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bapp.client.MotionClient;
import dev.bapp.core.Dance;
import dev.bapp.core.MusicWheel;
import dev.bapp.core.Squeeze;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderItemInFrameEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

final class PlushClient {
    private static final Dance.Samples SAMPLES = new Dance.Samples(), DISTANT = new Dance.Samples();
    private static final TabletPreferences PREFERENCES = TabletPlatform.PREFERENCES;

    static void register(IEventBus bus) {
        bus.addListener(PlushClient::renderers);
        bus.addListener(
                (FMLClientSetupEvent event) ->
                        event.enqueueWork(
                                () -> MenuScreens.register(Bapp.MENU.get(), SewingScreen::new)));
        MotionClient.init(bus);
        PlushParticles.init(bus);
        MinecraftForge.EVENT_BUS.addListener(
                (TickEvent.ClientTickEvent.Post event) -> PlushInput.tick(Minecraft.getInstance()));
        MinecraftForge.EVENT_BUS.addListener(PlushClient::frame);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                Bapp.PLUSH.get(),
                context ->
                        new BlockEntityRenderer<PlushEntity>() {
                            @Override
                            public int getViewDistance() {
                                return PREFERENCES.range;
                            }

                            @Override
                            public void render(
                                    PlushEntity doll,
                                    float partial,
                                    PoseStack pose,
                                    MultiBufferSource buffers,
                                    int light,
                                    int overlay) {
                                placed(doll, partial, pose, buffers, light, overlay);
                            }
                        });
    }

    static final class Hand implements IClientItemExtensions {
        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            return Renderer.INSTANCE;
        }
    }

    // Lazy singleton, initialized only after Minecraft has created both dispatchers.
    private static final class Renderer extends BlockEntityWithoutLevelRenderer {
        private static final Renderer INSTANCE = new Renderer();

        private Renderer() {
            super(
                    Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                    Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(
                ItemStack stack,
                ItemDisplayContext context,
                PoseStack pose,
                MultiBufferSource buffers,
                int light,
                int overlay) {
            held(stack, context, pose, buffers, light, overlay);
        }
    }

    private static void frame(RenderItemInFrameEvent event) {
        if (!(event.getItemStack().getItem() instanceof PlushItem item)) {
            return;
        }
        var frame = event.getItemFrameEntity();
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.scale(.5f, .5f, .5f);
            int light =
                    frame.getType() == EntityType.GLOW_ITEM_FRAME
                            ? LightTexture.FULL_BRIGHT
                            : event.getPackedLight();
            framePose(pose, frame.getDirection());
            draw(
                    item.getBlock().defaultBlockState(),
                    pose,
                    event.getMultiBufferSource(),
                    light,
                    OverlayTexture.NO_OVERLAY,
                    0,
                    1,
                    1,
                    0,
                    null,
                    null,
                    0);
            event.setCanceled(true);
        } finally {
            pose.popPose();
        }
    }

    private static void framePose(PoseStack poses, Direction direction) {
        if (direction.getAxis().isHorizontal()) {
            poses.translate(-.5, -6.5 / 16, -.5 - .32);
        } else {
            poses.mulPose(Axis.XP.rotationDegrees(-90));
            if (direction == Direction.DOWN) {
                poses.mulPose(Axis.YP.rotationDegrees(180));
            }
            poses.translate(-.5, 0, -.5);
        }
    }

    private static void held(
            ItemStack stack,
            ItemDisplayContext context,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        var poseValue =
                switch (context) {
                    case FIRST_PERSON_LEFT_HAND,
                            FIRST_PERSON_RIGHT_HAND,
                            THIRD_PERSON_LEFT_HAND,
                            THIRD_PERSON_RIGHT_HAND ->
                            PlushInput.pose(stack);
                    default -> Squeeze.REST;
                };
        float height = poseValue.height();
        draw(
                ((PlushItem) stack.getItem()).getBlock().defaultBlockState(),
                pose,
                buffers,
                light,
                overlay,
                0,
                (float) (1 / Math.sqrt(height)),
                height,
                poseValue.radians(),
                null,
                null,
                0);
    }

    private static void placed(
            PlushEntity doll,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        if (doll.getLevel() == null || !(doll.getBlockState().getBlock() instanceof PlushBlock))
            return;
        long tick = doll.getLevel().getGameTime();
        PlushParticles.observe(doll);
        var action =
                !PREFERENCES.dance || doll.pinned() || MusicWheel.DEFAULT.equals(doll.action)
                        ? null
                        : Motions.catalogue().wheel().resolve(doll.target(), doll.action);
        var time =
                action != null
                                && action.clip() != null
                                && (!action.oneShot() || doll.actionStart != Long.MIN_VALUE)
                        ? action.time(doll.clock, doll.actionStart, tick, partial)
                        : OptionalDouble.empty();
        if (time.isPresent() && !MotionClient.compatible(doll.target(), action)) {
            time = OptionalDouble.empty();
        }
        var dance = Dance.REST;
        if (PREFERENCES.dance && time.isEmpty()) {
            if (doll.pinned()) {
                dance = doll.dancePose(tick, partial);
            } else if (doll.clock.beat() > 0) {
                boolean distant =
                        PREFERENCES.full < PREFERENCES.range
                                && doll.clock.stop() < 0
                                && !doll.getBlockPos()
                                        .closerToCenterThan(
                                                Minecraft.getInstance()
                                                        .gameRenderer
                                                        .getMainCamera()
                                                        .getPosition(),
                                                PREFERENCES.full);
                dance =
                        distant
                                ? DISTANT.get(doll.clock, tick, 0)
                                : SAMPLES.get(doll.clock, tick, partial);
            }
        }
        var press = doll.press().squash(tick, partial);
        var state = doll.getBlockState();
        draw(
                state,
                pose,
                buffers,
                light,
                overlay,
                doll.yaw(PREFERENCES.spin ? dance.degrees() : 0),
                dance.width() * press.width(),
                dance.height() * press.height(),
                0,
                doll,
                time.isPresent() ? action : null,
                time.orElse(0));
    }

    private static void draw(
            BlockState state,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay,
            float yaw,
            float width,
            float height,
            float angle,
            PlushEntity doll,
            MusicWheel.Action action,
            double time) {
        var mc = Minecraft.getInstance();
        pose.pushPose();
        try {
            pose.translate(.5, state.getValue(PlushBlock.LOWERED) ? -.5 : 0, .5);
            if (yaw != 0) {
                pose.mulPose(Axis.YP.rotationDegrees(yaw));
            }
            if (width != 1 || height != 1) {
                pose.scale(width, height, width);
            }
            pose.translate(-.5, 0, -.5);
            var model = mc.getBlockRenderer().getBlockModel(state);
            var buffer =
                    buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
            if (action != null
                    && MotionClient.animate(
                            doll.target(), action, time, pose, buffer, light, overlay)) {
                return;
            }
            if (doll == null
                    || !MusicWheel.DEFAULT.equals(doll.action)
                    || !MotionClient.idle(
                            doll.clock,
                            doll.press(),
                            doll.getLevel().getGameTime(),
                            model,
                            pose,
                            buffer,
                            light,
                            overlay)) {
                drawLayer(mc, model, pose, buffer, light, overlay, angle);
            }
            MotionClient.layers(
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                    pose,
                    buffers,
                    light,
                    overlay,
                    angle,
                    PlushClient::drawLayer);
        } finally {
            pose.popPose();
        }
    }

    private static void drawLayer(
            Minecraft mc,
            BakedModel model,
            PoseStack poses,
            VertexConsumer buffer,
            int light,
            int overlay,
            float angle) {
        if (angle == 0) {
            mc.getBlockRenderer()
                    .getModelRenderer()
                    .renderModel(poses.last(), buffer, null, model, 1, 1, 1, light, overlay);
        } else {
            // Feed local coordinates to the bend before applying hand, camera and player
            // transforms.
            mc.getBlockRenderer()
                    .getModelRenderer()
                    .renderModel(
                            new PoseStack().last(),
                            new SoftVertices(buffer, poses.last(), Squeeze.Bend.of(angle)),
                            null,
                            model,
                            1,
                            1,
                            1,
                            light,
                            overlay);
        }
    }

    private record SoftVertices(VertexConsumer out, PoseStack.Pose pose, Squeeze.Bend bend)
            implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            float mid = x - .5f;
            out.addVertex(pose, .5f + bend.x(mid, y), bend.y(mid, y), z);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(
                    pose, bend.cos() * x - bend.sin() * y, bend.sin() * x + bend.cos() * y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }
    }
}
