package dev.bapp.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bapp.CompanionLocate;
import dev.bapp.PlushEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Feed only the requested silhouette into this client's vanilla outline pass. No entity flags, team
 * colors or server effects are changed.
 */
final class LocateOutline {
    // The second pass must not redraw name tags, glint, shadows or non-outline layers.
    private static final VertexConsumer SKIP =
            new VertexConsumer() {
                public VertexConsumer addVertex(float x, float y, float z) {
                    return this;
                }

                public VertexConsumer setColor(int r, int g, int b, int a) {
                    return this;
                }

                public VertexConsumer setUv(float u, float v) {
                    return this;
                }

                public VertexConsumer setUv1(int u, int v) {
                    return this;
                }

                public VertexConsumer setUv2(int u, int v) {
                    return this;
                }

                public VertexConsumer setNormal(float x, float y, float z) {
                    return this;
                }
            };

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        var packet = LocateClient.current();
        if (packet == null || packet.markers().isEmpty() || !Feedback.LOCATE_EFFECT.get()) {
            return;
        }
        var mc = Minecraft.getInstance();
        var stage = IrisCompat.stage();
        if (mc.level == null || stage == IrisCompat.Stage.SHADOW) {
            return;
        }
        var levelRenderer = event.getLevelRenderer();
        boolean vanilla =
                stage == IrisCompat.Stage.VANILLA && levelRenderer.shouldShowEntityOutlines();
        var outlines = mc.renderBuffers().outlineBufferSource();
        MultiBufferSource only = type -> type.outline().map(outlines::getBuffer).orElse(SKIP);
        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var m : packet.markers()) {
            var pos = m.pos();
            Entity entity = null;
            PlushEntity plush = null;
            if (m.kind() == CompanionLocate.HELD
                    || m.kind() == CompanionLocate.DROP
                    || m.kind() == CompanionLocate.FRAME
                    || m.kind() == CompanionLocate.MOB) {
                entity = mc.level.getEntity(m.entityId());
                if (entity == null || entity == mc.player || entity.isRemoved()) {
                    continue;
                }
                if (m.kind() == CompanionLocate.DROP) {
                    if (!(entity instanceof ItemEntity drop)
                            || !LocateClient.matches(drop.getItem())) {
                        continue;
                    }
                } else if (m.kind() == CompanionLocate.FRAME) {
                    if (!(entity instanceof ItemFrame frame)
                            || !LocateClient.matches(frame.getItem())) {
                        continue;
                    }
                } else if (m.kind() == CompanionLocate.MOB) {
                    if (!(entity instanceof LivingEntity) || entity instanceof Player) {
                        continue;
                    }
                } else if (!(entity instanceof Player)) {
                    continue;
                }
                if (mc.shouldEntityAppearGlowing(entity)) {
                    continue;
                }
            } else {
                if (!mc.level.hasChunkAt(pos)) {
                    continue;
                }
                if (m.kind() == CompanionLocate.PLACED) {
                    if (!(mc.level.getBlockEntity(pos) instanceof PlushEntity doll)
                            || !doll.target().equals(m.role())) {
                        continue;
                    }
                    plush = doll;
                } else if (mc.level.getBlockEntity(pos) == null) {
                    continue;
                }
            }
            pose.pushPose();
            try {
                if (!vanilla || m.kind() == CompanionLocate.CONTAINER) {
                    AABB box = entity == null ? new AABB(pos) : entity.getBoundingBox();
                    var lines = mc.renderBuffers().bufferSource();
                    LevelRenderer.renderLineBox(
                            pose,
                            lines.getBuffer(RenderType.lines()),
                            box.move(-camera.x, -camera.y, -camera.z).inflate(.04),
                            .2f,
                            .9f,
                            1,
                            1);
                    lines.endBatch(RenderType.lines());
                    continue;
                }
                // NeoForge processes the outline target before AFTER_BLOCK_ENTITIES.
                levelRenderer.requestOutlineEffect();
                outlines.setColor(255, 255, 255, 255);
                if (plush != null) {
                    pose.translate(
                            pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                    PlushRenderer.placed(
                            plush,
                            partial,
                            pose,
                            only,
                            LightTexture.FULL_BRIGHT,
                            OverlayTexture.NO_OVERLAY);
                } else if (entity != null) {
                    drawEntity(mc, entity, partial, pose, only, camera);
                }
            } finally {
                pose.popPose();
            }
        }
    }

    private static void drawEntity(
            Minecraft mc,
            Entity entity,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            Vec3 camera) {
        var renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
        var offset =
                entity.getPosition(partial)
                        .add(renderer.getRenderOffset(entity, partial))
                        .subtract(camera);
        pose.translate(offset.x, offset.y, offset.z);
        renderer.render(
                entity,
                entity.getViewYRot(partial),
                partial,
                pose,
                buffers,
                LightTexture.FULL_BRIGHT);
    }
}
