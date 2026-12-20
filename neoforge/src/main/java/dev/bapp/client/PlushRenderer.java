package dev.bapp.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.core.Squeeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import java.lang.reflect.Method;

final class PlushRenderer extends BlockEntityWithoutLevelRenderer {
    private static final String IRIS_BUFFER_WRAPPER = "net.irisshaders.iris.layer.BufferSourceWrapper";
    private static final Method IRIS_GET_ORIGINAL = findIrisGetOriginal();

    PlushRenderer(Minecraft mc) { super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()); }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
            MultiBufferSource buffers, int light, int overlay) {
        if (!(stack.getItem() instanceof PlushItem item)) return;
        Squeeze.Pose motion = switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND ->
                    ClientSetup.pose(stack);
            default -> Squeeze.REST;
        };
        poses.pushPose();
        float width = (float)(1/Math.sqrt(motion.height()));
        poses.translate(.5,0,.5);
        poses.scale(width, motion.height(), width);
        poses.translate(-.5,0,-.5);
        draw(item.getBlock().defaultBlockState(), poses, buffers, light, overlay, motion.radians(), false);
        poses.popPose();
    }

    static void placed(PlushEntity entity, float partial, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = entity.getBlockState();
        Feedback.observe(entity);
        poses.pushPose();
        poses.translate(.5, state.getValue(PlushBlock.LOWERED) ? -.5 : 0, .5);
        long tick = entity.getLevel().getGameTime();
        var pose = entity.clock().sample(tick, partial);
        var press = entity.press().squash(tick, partial);
        poses.mulPose(Axis.YP.rotationDegrees(pose.degrees() - 22.5f * state.getValue(PlushBlock.ROTATION)));
        poses.scale(pose.width() * press.width(), pose.height() * press.height(), pose.width() * press.width());
        poses.translate(-.5,0,-.5);
        draw(state,poses,buffers,light,overlay,0,true);
        poses.popPose();
    }

    private static void draw(BlockState state, PoseStack poses, MultiBufferSource buffers, int light, int overlay,
            float angle, boolean placed) {
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(state);
        boolean translucent = model.getRenderTypes(state, RandomSource.create(42), ModelData.EMPTY)
                .contains(RenderType.translucent());
        var layer = translucent
                ? RenderType.translucent()
                : RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
        // Iris tags every layer requested from a block-entity buffer as a
        // block-entity draw. Photon disables that translucent program on
        // 1.21.1, so ask the original buffer for the terrain translucent layer
        // instead. Vanilla buffers are already unwrapped and are left alone.
        var source = translucent && placed ? irisOriginal(buffers) : buffers;
        var buffer = source.getBuffer(layer);
        if (angle == 0) {
            mc.getItemRenderer().renderModelLists(model, ItemStack.EMPTY, light, overlay, poses, buffer);
        } else {
            // Feed local coordinates to the bend before applying hand, camera and player transforms.
            mc.getItemRenderer().renderModelLists(model, ItemStack.EMPTY, light, overlay, new PoseStack(),
                    new SoftVertices(buffer, poses.last(), Squeeze.Bend.of(angle)));
        }
    }

    private static Method findIrisGetOriginal() {
        try {
            return Class.forName(IRIS_BUFFER_WRAPPER, false, PlushRenderer.class.getClassLoader())
                    .getMethod("getOriginal");
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError ignored) {
            return null;
        }
    }

    private static MultiBufferSource irisOriginal(MultiBufferSource buffers) {
        if (IRIS_GET_ORIGINAL == null || !IRIS_GET_ORIGINAL.getDeclaringClass().isInstance(buffers)) return buffers;
        try {
            return (MultiBufferSource) IRIS_GET_ORIGINAL.invoke(buffers);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return buffers;
        }
    }

    private record SoftVertices(VertexConsumer out, PoseStack.Pose pose, Squeeze.Bend bend) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            float mid = x-.5f;
            out.addVertex(pose, .5f+bend.x(mid,y), bend.y(mid,y),z);
            return this;
        }
        @Override public VertexConsumer setNormal(float x,float y,float z) {
            out.setNormal(pose,bend.cos()*x-bend.sin()*y,bend.sin()*x+bend.cos()*y,z);
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { out.setColor(r,g,b,a); return this; }
        @Override public VertexConsumer setUv(float u,float v) { out.setUv(u,v); return this; }
        @Override public VertexConsumer setUv1(int u,int v) { out.setUv1(u,v); return this; }
        @Override public VertexConsumer setUv2(int u,int v) { out.setUv2(u,v); return this; }
    }
}
