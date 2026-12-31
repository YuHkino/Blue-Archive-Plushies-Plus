package dev.bapp;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.gameevent.GameEvent;

final class PartnerRescue {
    private static final String KEY = CompanionIdentity.PREFIX + "charged";

    static void init() {
        ServerLivingEntityEvents.ALLOW_DEATH.register(
                (entity, damage, amount) -> !(entity instanceof Player p && rescue(p, damage)));
    }

    static boolean charged(ItemStack stack) {
        return FabricPartners.numbered(stack)
                && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .getUnsafe()
                        .getBoolean(KEY);
    }

    static boolean charge(Player p, ItemStack stack, ItemStack fuel) {
        if (!p.isAlive()
                || !PartnerLife.owned(p, stack)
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
            if (!charged(stack) || !PartnerLife.owned(p, stack)) {
                continue;
            }
            // Consume before invoking any effects that could cause a nested event.
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(KEY));
            p.getInventory().setChanged();
            p.setHealth(1);
            VoiceCue.send(p, stack, "rescue");
            RescueBurst.send(p, Bapp.COLORS.getOrDefault(FabricPartners.role(stack), 0xffcd50));
            PartnerLife.event(p, stack, "rescue");
            Patterns.signal(p, stack.getItem(), "rescue", "");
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
