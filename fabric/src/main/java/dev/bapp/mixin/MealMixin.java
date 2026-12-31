package dev.bapp.mixin;

import dev.bapp.client.Feedback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class MealMixin {
    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void bappMeal(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer p
                && p.getUseItem().getUseAnimation() == UseAnim.EAT) {
            Feedback.meal(p);
        }
    }
}
