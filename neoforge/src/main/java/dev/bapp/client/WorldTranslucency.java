package dev.bapp.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bapp.core.FrameBatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Only world overlays are deferred. Items, shadows and the cutout body never enter this batch. */
public final class WorldTranslucency {
    private static final FrameBatch<Vertices> FRAME = new FrameBatch<>();

    private static final class Vertices implements FrameBatch.Batch {
        private final ByteBufferBuilder storage = new ByteBufferBuilder(4096);
        private final MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(storage);
        public void close() { storage.close(); }
        void draw() { buffers.endBatch(RenderType.translucent()); }
    }

    public static void begin() { FRAME.begin(Minecraft.getInstance().level); }
    public static void end() { FRAME.end(); }

    static VertexConsumer buffer(MultiBufferSource normal) {
        switch (IrisCompat.stage()) {
            case SHADOW: return null; // cast only the fabric shadow
            case WORLD:
                var batch = FRAME.acquire(Minecraft.getInstance().level, Vertices::new);
                if (batch != null) return batch.buffers.getBuffer(RenderType.translucent());
                break;
            case VANILLA: break;
        }
        return normal.getBuffer(RenderType.translucent());
    }

    public static void beforeLayer(RenderType layer) {
        if (!FRAME.pending() || layer != RenderType.translucent()) return;
        var stage = IrisCompat.stage();
        if (stage == IrisCompat.Stage.SHADOW) return;
        FRAME.flush(stage == IrisCompat.Stage.WORLD ? Minecraft.getInstance().level : null, Vertices::draw);
    }
}
