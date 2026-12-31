package dev.bapp.mixin;

import dev.bapp.client.WorldTranslucency;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bapp$beginWorld(CallbackInfo ci) {
        WorldTranslucency.begin();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void bapp$endWorld(CallbackInfo ci) {
        WorldTranslucency.end();
    }

    // Iris sets its terrain phase at HEAD with the default injection order (1000).
    @Inject(method = "renderSectionLayer", at = @At("HEAD"), order = 1100)
    private void bapp$flushIrisPlushTranslucency(
            RenderType layer,
            double x,
            double y,
            double z,
            Matrix4f projection,
            Matrix4f frustum,
            CallbackInfo ci) {
        WorldTranslucency.beforeLayer(layer);
    }
}
