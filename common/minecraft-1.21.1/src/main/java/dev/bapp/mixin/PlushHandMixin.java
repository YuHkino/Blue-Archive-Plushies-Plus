package dev.bapp.mixin;

import dev.bapp.PlushItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class PlushHandMixin {
    // Suppress the equip-height reset only during the active squeeze. Placement and swaps stay
    // vanilla.
    @Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
    private void bapp$steady(InteractionHand hand, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (PlushItem.squeezing(player, hand)) {
            ci.cancel();
        }
    }
}
