package dev.bapp.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bapp.core.FrameBatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.item.ItemDisplayContext;

/** Only world-space geometry may survive until the translucent terrain pass. */
public final class WorldTranslucency {
    private static final FrameBatch<Vertices> FRAME = new FrameBatch<>();

    private static final class Vertices implements FrameBatch.Batch {
        private final ByteBufferBuilder storage = new ByteBufferBuilder(4096);
        private final MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(storage);

        public void close() {
            storage.close();
        }

        void draw() {
            buffers.endBatch(RenderType.translucent());
        }
    }

    public static void begin() {
        FRAME.begin(Minecraft.getInstance().level);
    }

    public static void end() {
        FRAME.end();
    }

    static VertexConsumer buffer(MultiBufferSource normal, ItemDisplayContext context) {
        // GUI and first person have their own projection and draw time.
        if (context != null && !worldItem(context)) {
            return normal.getBuffer(RenderType.translucent());
        }
        switch (IrisCompat.stage()) {
            case SHADOW:
                return null; // cast only the fabric shadow
            case WORLD:
                var batch = FRAME.acquire(Minecraft.getInstance().level, Vertices::new);
                if (batch != null) {
                    return batch.buffers.getBuffer(RenderType.translucent());
                }
                break;
            case VANILLA:
                break;
        }
        return normal.getBuffer(
                context == null ? RenderType.translucent() : Sheets.translucentItemSheet());
    }

    private static boolean worldItem(ItemDisplayContext context) {
        return switch (context) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD, GROUND, FIXED -> true;
            default -> false;
        };
    }

    public static void beforeLayer(RenderType layer) {
        if (!FRAME.pending() || layer != RenderType.translucent()) {
            return;
        }
        var stage = IrisCompat.stage();
        if (stage == IrisCompat.Stage.SHADOW) {
            return;
        }
        FRAME.flush(
                stage == IrisCompat.Stage.WORLD ? Minecraft.getInstance().level : null,
                Vertices::draw);
    }
}
