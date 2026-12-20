package dev.bapp.mixin;

import dev.bapp.client.PlushRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderSectionLayer", at = @At("HEAD"))
    private void bapp$flushIrisPlushTranslucency(RenderType layer, double x, double y, double z,
                                                 Matrix4f projection, Matrix4f frustum, CallbackInfo ci) {
        PlushRenderer.beforeTranslucentLayer(layer);
    }
}
