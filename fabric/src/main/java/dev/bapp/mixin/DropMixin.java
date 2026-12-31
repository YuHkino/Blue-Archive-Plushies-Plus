package dev.bapp.mixin;

import dev.bapp.PartnerRecovery;
import dev.bapp.PartnerSettings;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemEntity.class)
abstract class DropMixin {
    @Shadow private int age;

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void bapp$pickup(Player p, CallbackInfo ci) {
        if (!PartnerSettings.allowed(p, ((ItemEntity) (Object) this).getItem())) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void bappRecover(CallbackInfo ci) {
        var item = (ItemEntity) (Object) this;
        boolean falling = item.getY() < item.level().getMinBuildHeight() - 64;
        if ((falling || age >= 5999) && PartnerRecovery.expiring(item, falling)) {
            ci.cancel();
        }
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void bappProtect(
            DamageSource damage, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (PartnerRecovery.protectedDrop((ItemEntity) (Object) this, damage)) {
            ci.setReturnValue(false);
        }
    }
}
