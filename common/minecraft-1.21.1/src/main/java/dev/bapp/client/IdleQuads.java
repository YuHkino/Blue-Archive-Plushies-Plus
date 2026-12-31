package dev.bapp.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.bapp.core.Dance;
import dev.bapp.core.Press;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** ItemRenderer's empty-stack path for ordinary stationary plush models only. */
final class IdleQuads {
    private IdleQuads() {}

    static boolean settled(Dance clock, Press press, long tick) {
        return (clock.beat() <= 0 || clock.stop() >= 0 && tick - clock.stop() >= Dance.TAIL_TICKS)
                && (press.start() < 0
                        || press.stop() >= 0 && tick - press.stop() >= Press.RELEASE_TICKS);
    }

    static void draw(
            SimpleBakedModel model,
            PoseStack.Pose pose,
            BufferBuilder buffer,
            int light,
            int overlay) {
        var random = RandomSource.create(42L);
        for (Direction direction : Direction.values()) {
            random.setSeed(42L);
            submit(model.getQuads(null, direction, random), pose, buffer, light, overlay);
        }
        random.setSeed(42L);
        submit(model.getQuads(null, null, random), pose, buffer, light, overlay);
    }

    private static void submit(
            List<BakedQuad> faces,
            PoseStack.Pose pose,
            BufferBuilder buffer,
            int light,
            int overlay) {
        if (faces.isEmpty()) {
            return;
        }
        // Same arguments as NeoForge's readExistingColor overload, once per list rather than per
        // face.
        float[] brightness = {1, 1, 1, 1};
        int[] lights = {light, light, light, light};
        for (var face : faces) {
            buffer.putBulkData(pose, face, brightness, 1, 1, 1, 1, lights, overlay, true);
        }
    }
}
