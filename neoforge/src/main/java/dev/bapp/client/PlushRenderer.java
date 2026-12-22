package dev.bapp.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.core.Squeeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

public final class PlushRenderer extends BlockEntityWithoutLevelRenderer {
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
        draw(item.getBlock().defaultBlockState(), poses, buffers, light, overlay, motion.radians(), context);
        poses.popPose();
    }

    static void placed(PlushEntity entity, float partial, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = entity.getBlockState();
        if (Feedback.DANCE.get() && !entity.pinned()) Feedback.observe(entity);
        poses.pushPose();
        poses.translate(.5, state.getValue(PlushBlock.LOWERED) ? -.5 : 0, .5);
        long tick = entity.getLevel().getGameTime();
        var action=Motions.catalogue().wheel().resolve(entity.target(),entity.action());
        var time=action.clip()!=null && Feedback.DANCE.get() && !entity.pinned()
                && (!action.oneShot() || entity.actionStart()!=Long.MIN_VALUE)
                && MotionModels.compatible(entity.target(),action)
                ? action.time(entity.clock(),entity.actionStart(),tick,partial) : java.util.OptionalDouble.empty();
        var pose = time.isPresent() ? dev.bapp.core.Dance.REST
                : Feedback.DANCE.get() ? entity.dancePose(tick, partial) : dev.bapp.core.Dance.REST;
        var press = entity.press().squash(tick, partial);
        poses.mulPose(Axis.YP.rotationDegrees(entity.yaw(Feedback.SPIN.get() ? pose.degrees() : 0)));
        poses.scale(pose.width() * press.width(), pose.height() * press.height(), pose.width() * press.width());
        poses.translate(-.5,0,-.5);
        if(time.isPresent()) {
            MotionModels.transform(poses,action.clip().root().sample(time.getAsDouble()));
            if(action.clip().hasParts()) MotionModels.draw(entity.target(),action,time.getAsDouble(),poses,
                    buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS)),light,overlay);
            else draw(state,poses,buffers,light,overlay,0,null);
        } else draw(state,poses,buffers,light,overlay,0,null);
        poses.popPose();
    }

    private static void draw(BlockState state, PoseStack poses, MultiBufferSource buffers, int light, int overlay,
            float angle, ItemDisplayContext context) {
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(state);
        drawLayer(mc,model,poses,buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS)),
                light,overlay,angle);
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (var layer : PlushMaterials.layers(id)) {
            var extra = mc.getModelManager().getModel(layer.model());
            if (extra == mc.getModelManager().getMissingModel()) continue;
            VertexConsumer buffer = switch (layer.pass()) {
                case TRANSLUCENT -> WorldTranslucency.buffer(buffers,context);
            };
            if (buffer != null) drawLayer(mc,extra,poses,buffer,light,overlay,angle);
        }
    }

    private static void drawLayer(Minecraft mc, BakedModel model, PoseStack poses, VertexConsumer buffer,
                                  int light, int overlay, float angle) {
        if (angle == 0) {
            mc.getItemRenderer().renderModelLists(model, ItemStack.EMPTY, light, overlay, poses, buffer);
        } else {
            // Feed local coordinates to the bend before applying hand, camera and player transforms.
            mc.getItemRenderer().renderModelLists(model, ItemStack.EMPTY, light, overlay, new PoseStack(),
                    new SoftVertices(buffer, poses.last(), Squeeze.Bend.of(angle)));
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
