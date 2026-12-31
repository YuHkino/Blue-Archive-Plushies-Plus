package dev.bapp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.bapp.FabricClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemFrameRenderer.class)
abstract class FrameRendererMixin {
    @WrapOperation(
            method =
                    "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"))
    private void bapp$render(
            ItemRenderer renderer,
            ItemStack stack,
            ItemDisplayContext context,
            int light,
            int overlay,
            PoseStack pose,
            MultiBufferSource buffers,
            Level level,
            int seed,
            Operation<Void> original,
            ItemFrame frame) {
        if (!FabricClient.framed(stack, frame.getDirection(), pose, buffers, light, overlay)) {
            original.call(renderer, stack, context, light, overlay, pose, buffers, level, seed);
        }
    }
}
