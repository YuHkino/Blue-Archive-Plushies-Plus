package dev.bapp;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.gameevent.GameEvent;

final class PartnerRescue {
    private static final String KEY = CompanionIdentity.PREFIX + "charged";

    static boolean charged(ItemStack stack) {
        return Partners.numbered(stack)
                && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .getUnsafe()
                        .getBoolean(KEY);
    }

    static boolean charge(Player p, ItemStack stack, ItemStack fuel) {
        if (!p.isAlive()
                || !PartnerLife.owned(p, stack)
                || !Partners.canPlace((ServerLevel) p.level(), p, stack)
                || !fuel.is(Items.TOTEM_OF_UNDYING)
                || charged(stack)) {
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putBoolean(KEY, true));
        fuel.consume(1, p);
        PartnerLife.event(p, stack, "charge");
        p.getInventory().setChanged();
        p.level()
                .playSound(
                        null,
                        p.blockPosition(),
                        SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS,
                        1,
                        .9f);
        return true;
    }

    static boolean rescue(Player p, DamageSource damage) {
        if (!(p.level() instanceof ServerLevel world)
                || damage.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || p.isHolding(Items.TOTEM_OF_UNDYING)) {
            return false;
        }
        for (var hand : InteractionHand.values()) {
            var stack = p.getItemInHand(hand);
            if (!charged(stack)
                    || !PartnerLife.owned(p, stack)
                    || !Partners.available(world, p, stack)) {
                continue;
            }
            // Consume before invoking any effects that could cause a nested event.
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(KEY));
            p.getInventory().setChanged();
            p.setHealth(1);
            world.sendParticles(
                    ParticleTypes.TOTEM_OF_UNDYING,
                    p.getX(),
                    p.getY() + 1,
                    p.getZ(),
                    30,
                    0.4,
                    0.5,
                    0.4,
                    0.1);
            PartnerLife.event(p, stack, "rescue");
            VariantUnlocks.signalBase(p, Partners.role(stack), "rescue", "");
            p.removeAllEffects();
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
            p.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
            world.playSound(
                    null,
                    p.blockPosition(),
                    SoundEvents.TOTEM_USE,
                    SoundSource.PLAYERS,
                    .28f,
                    1.13f);
            return true;
        }
        return false;
    }
}
