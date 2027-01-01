package dev.bapp;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/** Only outline positions confirmed by a short server lease. */
final class TabletHint {
    private static TabletMarker current;
    private static long until;

    static void accept(TabletMarker packet) {
        current = packet.targets().isEmpty() ? null : packet;
        until = Util.getMillis() + 3000;
    }

    static void clear() {
        current = null;
    }

    static void render(RenderLevelStageEvent event) {
        if (current == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES)
            return;
        var mc = Minecraft.getInstance();
        if (mc.level == null
                || !mc.level.dimension().location().equals(current.dimension())
                || Util.getMillis() >= until) {
            clear();
            return;
        }
        var eye = event.getCamera().getPosition();
        var pose = new PoseStack();
        // Forge 52 passes the same matrix to both arguments at AFTER_ENTITIES.
        pose.mulPose(event.getProjectionMatrix());
        var buffers = mc.renderBuffers().bufferSource();
        for (var point : current.targets()) {
            var entity = point.entity() < 0 ? null : mc.level.getEntity(point.entity());
            var box = entity == null ? new AABB(point.pos()) : entity.getBoundingBox();
            if (box.getCenter().distanceToSqr(eye) > 80 * 80) {
                continue;
            }
            LevelRenderer.renderLineBox(
                    pose,
                    buffers.getBuffer(RenderType.lines()),
                    box.inflate(.055).move(-eye.x, -eye.y, -eye.z),
                    .12f,
                    .88f,
                    1f,
                    1f);
        }
        buffers.endBatch(RenderType.lines());
    }
}
