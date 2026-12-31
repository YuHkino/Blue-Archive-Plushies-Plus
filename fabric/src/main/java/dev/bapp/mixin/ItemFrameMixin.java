package dev.bapp.mixin;

import dev.bapp.FrameGuard;
import dev.bapp.PartnerSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemFrame.class)
abstract class ItemFrameMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void bapp$protect(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (source.getEntity() instanceof Player p
                && !PartnerSettings.allowed(p, ((ItemFrame) (Object) this).getItem())) {
            ci.setReturnValue(false);
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void bapp$validate(
            Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        if (!FrameGuard.allowed((ItemFrame) (Object) this, player, hand)) {
            ci.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(
            method = "interact",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
    private void bapp$insert(
            Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        FrameGuard.placed((ItemFrame) (Object) this, player, hand);
    }

    @Inject(method = "setItem(Lnet/minecraft/world/item/ItemStack;Z)V", at = @At("HEAD"))
    private void bapp$remove(ItemStack stack, boolean update, CallbackInfo ci) {
        FrameGuard.track((ItemFrame) (Object) this, false);
    }

    @Inject(method = "setItem(Lnet/minecraft/world/item/ItemStack;Z)V", at = @At("RETURN"))
    private void bapp$track(ItemStack stack, boolean update, CallbackInfo ci) {
        var frame = (ItemFrame) (Object) this;
        if (frame.level() instanceof ServerLevel world
                && FrameGuard.partner(frame)
                && world.getEntity(frame.getUUID()) == frame) {
            FrameGuard.track(frame, true);
        }
    }

    @Inject(method = "getPickResult", at = @At("RETURN"), cancellable = true)
    private void bapp$pick(CallbackInfoReturnable<ItemStack> ci) {
        ci.setReturnValue(FrameGuard.pick(ci.getReturnValue()));
    }

    @Inject(
            method = "dropItem(Lnet/minecraft/world/entity/Entity;Z)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/decoration/ItemFrame;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private void bapp$return(Entity source, boolean dropFrame, CallbackInfo ci) {
        var frame = (ItemFrame) (Object) this;
        if (source instanceof Player p
                && p.hasInfiniteMaterials()
                && !frame.level().isClientSide
                && FrameGuard.partner(frame)) {
            var item = frame.getItem().copy();
            frame.setItem(ItemStack.EMPTY);
            p.getInventory().placeItemBackInInventory(item);
        }
    }
}
