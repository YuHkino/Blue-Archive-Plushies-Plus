package dev.bapp.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.core.Dance;
import dev.bapp.core.MusicWheel;
import dev.bapp.core.Squeeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

public final class PlushRenderer extends BlockEntityWithoutLevelRenderer {
    private static final boolean STANDARD_RENDERER =
            !ModList.get().isLoaded("sodium")
                    && !ModList.get().isLoaded("embeddium")
                    && !ModList.get().isLoaded("iris");
    private static final Dance.Samples SMOOTH = new Dance.Samples(), DISTANT = new Dance.Samples();

    PlushRenderer(Minecraft mc) {
        super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }

    /**
     * Vanilla has already applied the frame's facing and its eight rotation steps. Local -Z is
     * outward. Render in that basis without the item's extra FIXED yaw.
     */
    static void inFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent event) {
        if (!(event.getItemStack().getItem() instanceof PlushItem item)) {
            return;
        }
        var frame = event.getItemFrameEntity();
        var poses = event.getPoseStack();
        int light =
                frame.getType() == net.minecraft.world.entity.EntityType.GLOW_ITEM_FRAME
                        ? 15728880
                        : event.getPackedLight();
        poses.pushPose();
        try {
            poses.scale(.5f, .5f, .5f);
            framePose(poses, frame.getDirection());
            draw(
                    item.getBlock().defaultBlockState(),
                    poses,
                    event.getMultiBufferSource(),
                    light,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    0,
                    ItemDisplayContext.FIXED);
        } finally {
            poses.popPose();
        }
        event.setCanceled(true);
    }

    private static void framePose(PoseStack poses, net.minecraft.core.Direction direction) {
        if (direction.getAxis().isHorizontal()) {
            poses.translate(-.5, -6.5 / 16, -.5 - .32);
        } else {
            poses.mulPose(Axis.XP.rotationDegrees(-90));
            if (direction == net.minecraft.core.Direction.DOWN) {
                poses.mulPose(Axis.YP.rotationDegrees(180));
            }
            poses.translate(-.5, 0, -.5);
        }
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext context,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        if (!(stack.getItem() instanceof PlushItem item)) {
            return;
        }
        Squeeze.Pose motion =
                switch (context) {
                    case FIRST_PERSON_LEFT_HAND,
                            FIRST_PERSON_RIGHT_HAND,
                            THIRD_PERSON_LEFT_HAND,
                            THIRD_PERSON_RIGHT_HAND ->
                            ClientSetup.pose(stack);
                    default -> Squeeze.REST;
                };
        poses.pushPose();
        if (motion.height() != 1) {
            float width = (float) (1 / Math.sqrt(motion.height()));
            poses.translate(.5, 0, .5);
            poses.scale(width, motion.height(), width);
            poses.translate(-.5, 0, -.5);
        }
        draw(
                item.getBlock().defaultBlockState(),
                poses,
                buffers,
                light,
                overlay,
                motion.radians(),
                context);
        poses.popPose();
    }

    static void placed(
            PlushEntity entity,
            float partial,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        BlockState state = entity.getBlockState();
        boolean animate = Feedback.DANCE.get();
        boolean free = animate && !entity.pinned();
        if (free) {
            Feedback.observe(entity);
        }
        poses.pushPose();
        poses.translate(.5, state.getValue(PlushBlock.LOWERED) ? -.5 : 0, .5);
        long tick = entity.getLevel().getGameTime();
        var action =
                free && !MusicWheel.DEFAULT.equals(entity.action())
                        ? Motions.catalogue().wheel().resolve(entity.target(), entity.action())
                        : null;
        var time =
                action != null
                                && action.clip() != null
                                && (!action.oneShot() || entity.actionStart() != Long.MIN_VALUE)
                        ? action.time(entity.clock(), entity.actionStart(), tick, partial)
                        : java.util.OptionalDouble.empty();
        if (time.isPresent() && !MotionModels.compatible(entity.target(), action)) {
            time = java.util.OptionalDouble.empty();
        }
        Dance.Pose pose = Dance.REST;
        if (animate && time.isEmpty()) {
            if (entity.pinned()) {
                pose = entity.dancePose(tick, partial);
            } else if (entity.clock().beat() > 0) {
                int range = Feedback.FULL_DISTANCE.get();
                boolean distant =
                        range < Feedback.RANGE.get()
                                && entity.clock().stop() < 0
                                && !entity.getBlockPos()
                                        .closerToCenterThan(
                                                Minecraft.getInstance()
                                                        .gameRenderer
                                                        .getMainCamera()
                                                        .getPosition(),
                                                range);
                pose =
                        distant
                                ? DISTANT.get(entity.clock(), tick, 0)
                                : SMOOTH.get(entity.clock(), tick, partial);
            }
        }
        var press = entity.press().squash(tick, partial);
        float yaw = entity.yaw(Feedback.SPIN.get() ? pose.degrees() : 0);
        if (yaw != 0) {
            poses.mulPose(Axis.YP.rotationDegrees(yaw));
        }
        float width = pose.width() * press.width(), height = pose.height() * press.height();
        if (width != 1 || height != 1) {
            poses.scale(width, height, width);
        }
        poses.translate(-.5, 0, -.5);
        if (time.isPresent()) {
            MotionModels.transform(
                    poses, MotionModels.sample(action.clip().root(), time.getAsDouble()));
            if (action.clip().hasParts()) {
                MotionModels.draw(
                        entity.target(),
                        action,
                        time.getAsDouble(),
                        poses,
                        buffers.getBuffer(
                                RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS)),
                        light,
                        overlay);
            } else {
                draw(state, poses, buffers, light, overlay, 0, null);
            }
        } else {
            boolean idle =
                    !entity.pinned()
                            && action == null
                            && IdleQuads.settled(entity.clock(), entity.press(), tick);
            draw(state, poses, buffers, light, overlay, 0, null, idle);
        }
        poses.popPose();
    }

    private static void draw(
            BlockState state,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay,
            float angle,
            ItemDisplayContext context) {
        draw(state, poses, buffers, light, overlay, angle, context, false);
    }

    private static void draw(
            BlockState state,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay,
            float angle,
            ItemDisplayContext context,
            boolean idle) {
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(state);
        var base = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        if (idle
                && STANDARD_RENDERER
                && model.getClass() == SimpleBakedModel.class
                && base.getClass() == BufferBuilder.class) {
            IdleQuads.draw(
                    (SimpleBakedModel) model, poses.last(), (BufferBuilder) base, light, overlay);
        } else {
            drawLayer(mc, model, poses, base, light, overlay, angle);
        }
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (var layer : PlushMaterials.layers(id)) {
            var extra = mc.getModelManager().getModel(layer.model());
            if (extra == mc.getModelManager().getMissingModel()) {
                continue;
            }
            VertexConsumer buffer =
                    switch (layer.pass()) {
                        case TRANSLUCENT -> WorldTranslucency.buffer(buffers, context);
                    };
            if (buffer != null) {
                drawLayer(mc, extra, poses, buffer, light, overlay, angle);
            }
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
            mc.getItemRenderer()
                    .renderModelLists(model, ItemStack.EMPTY, light, overlay, poses, buffer);
        } else {
            // Feed local coordinates to the bend before applying hand, camera and player
            // transforms.
            mc.getItemRenderer()
                    .renderModelLists(
                            model,
                            ItemStack.EMPTY,
                            light,
                            overlay,
                            new PoseStack(),
                            new SoftVertices(buffer, poses.last(), Squeeze.Bend.of(angle)));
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
