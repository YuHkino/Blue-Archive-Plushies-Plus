package dev.bapp.mixin;

import dev.bapp.Patterns;
import java.util.Collection;
import net.minecraft.advancements.critereon.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Observe successful vanilla actions, even after the player has earned the advancement.
@Mixin(TradeTrigger.class)
abstract class TradeSignal {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void bappSignal(
            ServerPlayer p, AbstractVillager merchant, ItemStack stack, CallbackInfo ci) {
        Patterns.signalHands(p, "trade", "");
    }
}

@Mixin(FishingRodHookedTrigger.class)
abstract class FishingRodHookedSignal {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void bappSignal(
            ServerPlayer p,
            ItemStack rod,
            FishingHook hook,
            Collection<ItemStack> loot,
            CallbackInfo ci) {
        if (!loot.isEmpty()) {
            Patterns.signalHands(p, "fish", "");
        }
    }
}

@Mixin(TameAnimalTrigger.class)
abstract class TameAnimalSignal {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void bappSignal(ServerPlayer p, Animal animal, CallbackInfo ci) {
        Patterns.signalHands(
                p, "tame", BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).toString());
    }
}

@Mixin(BredAnimalsTrigger.class)
abstract class BredAnimalsSignal {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void bappSignal(
            ServerPlayer p, Animal first, Animal second, AgeableMob child, CallbackInfo ci) {
        if (child != null) {
            Patterns.signalHands(
                    p, "breed", BuiltInRegistries.ENTITY_TYPE.getKey(child.getType()).toString());
        }
    }
}

@Mixin(ConsumeItemTrigger.class)
abstract class ConsumeItemSignal {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void bappSignal(ServerPlayer p, ItemStack stack, CallbackInfo ci) {
        var anim = stack.getUseAnimation();
        if (anim == UseAnim.EAT || anim == UseAnim.DRINK) {
            Patterns.signalHands(
                    p,
                    anim == UseAnim.EAT ? "eat" : "drink",
                    BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
    }
}

@Mixin(ResultSlot.class)
abstract class ResultSlotSignal {
    @Shadow @Final private Player player;
    @Shadow private int removeCount;

    @Inject(method = "checkTakeAchievements", at = @At("HEAD"))
    private void bappSignal(ItemStack stack, CallbackInfo ci) {
        if (removeCount > 0 && player instanceof ServerPlayer) {
            Patterns.signalHands(
                    player, "craft", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
    }
}

@Mixin(FurnaceResultSlot.class)
abstract class FurnaceResultSlotSignal {
    @Shadow @Final private Player player;
    @Shadow private int removeCount;

    @Inject(method = "checkTakeAchievements", at = @At("HEAD"))
    private void bappSignal(ItemStack stack, CallbackInfo ci) {
        if (removeCount > 0 && player instanceof ServerPlayer) {
            Patterns.signalHands(
                    player, "smelt", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
    }
}
