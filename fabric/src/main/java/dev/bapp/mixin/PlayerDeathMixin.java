package dev.bapp.mixin;

import dev.bapp.PartnerRecovery;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerDeathMixin {
    @Inject(method = "dropEquipment", at = @At("HEAD"))
    private void bappDeath(CallbackInfo ci) {
        PartnerRecovery.death((Player) (Object) this);
    }
}
