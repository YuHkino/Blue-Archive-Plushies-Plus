package dev.bapp;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.bapp.client.Feedback;
import dev.bapp.client.MotionClient;
import dev.bapp.client.jei.JeiFeatures;
import dev.bapp.core.*;
import java.util.OptionalDouble;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

public final class FabricClient implements ClientModInitializer {
    private static final Dance.Samples SAMPLES = new Dance.Samples(), DISTANT = new Dance.Samples();

    static final TabletPreferences PREFERENCES = new TabletPreferences();

    @Override
    public void onInitializeClient() {
        TabletPlatform.register();
        FabricParticles.init();
        if (FabricLoader.getInstance().isModLoaded("jei") && JeiFeatures.SUPPORTED) {
            ClientPlayNetworking.registerGlobalReceiver(
                    Prices.TYPE, (packet, ctx) -> Prices.update(packet.book()));
            ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> Prices.update(null));
        }
        LocationHint.init();
        NoticeHud.init();
        MotionClient.init();
        Feedback.init();
        ClientTickEvents.END_CLIENT_TICK.register(FabricInput::tick);
        MenuScreens.register(Bapp.menu, SewingScreen::new);
        BlockEntityRendererRegistry.register(
                Bapp.type,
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
        for (var item : Bapp.PLUSHIES.values()) {
            BuiltinItemRendererRegistry.INSTANCE.register(item, FabricClient::held);
        }
    }

    public static boolean framed(
            ItemStack stack,
            Direction direction,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        if (!(stack.getItem() instanceof PlushItem item)) {
            return false;
        }
        pose.pushPose();
        try {
            framePose(pose, direction);
            draw(
                    item.getBlock().defaultBlockState(),
                    pose,
                    buffers,
                    light,
                    overlay,
                    0,
                    1,
                    1,
                    0,
                    null,
                    null,
                    0);
        } finally {
            pose.popPose();
        }
        return true;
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
                            FabricInput.pose(stack);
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
        long tick = doll.getLevel().getGameTime();
        FabricParticles.observe(doll);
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
        var press = doll.press.squash(tick, partial);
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
                            doll.press,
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
                    FabricClient::drawLayer);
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
