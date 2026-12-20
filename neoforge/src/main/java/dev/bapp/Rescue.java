package dev.bapp;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.entity.living.*;
import org.joml.Vector3f;

public final class Rescue {
    private static final String KEY = Bapp.ID + ":charged";

    public static boolean charged(ItemStack stack) {
        return stack.getItem() instanceof PlushItem &&
                stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(KEY);
    }

    static void markCharged(ItemStack doll) {
        CustomData.update(DataComponents.CUSTOM_DATA,doll,tag -> tag.putBoolean(KEY,true));
    }

    public static boolean charge(Player player, ItemStack doll, ItemStack fuel) {
        if (!(doll.getItem() instanceof PlushItem) || !fuel.is(Items.TOTEM_OF_UNDYING) || charged(doll)) return false;
        if (!player.level().isClientSide) {
            markCharged(doll);
            fuel.consume(1, player);
            player.level().playSound(null,player.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1,.9f);
        }
        return true;
    }

    // Vanilla checks both hands for ordinary totems before posting LivingDeathEvent.
    public static void dying(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel level)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || event.isCanceled()) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack doll = player.getItemInHand(hand);
            if (!charged(doll)) continue;
            if (NeoForge.EVENT_BUS.post(new LivingUseTotemEvent(player,event.getSource(),doll,hand)).isCanceled()) continue;
            event.setCanceled(true);
            CustomData.update(DataComponents.CUSTOM_DATA,doll,tag -> tag.remove(KEY));
            player.setHealth(1);
            player.removeEffectsCuredBy(EffectCures.PROTECTED_BY_TOTEM);
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION,900,1));
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,100,1));
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,800,0));
            player.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
            Cue.send(player,doll.getItem(),"rescue");
            level.playSound(null,player.blockPosition(),SoundEvents.TOTEM_USE,SoundSource.PLAYERS,.28f,1.13f);
            int rgb = Bapp.COLORS.get(BuiltInRegistries.ITEM.getKey(doll.getItem()).getPath());
            for (int i=0; i<24; i++) {
                double a = i*Math.PI/12;
                int color = i%6==0 ? 0xffe6a6 : i%6==3 ? 0xfffaf5 : rgb;
                var dust = new DustParticleOptions(new Vector3f((color>>16)/255f,((color>>8)&255)/255f,(color&255)/255f),1.1f);
                level.sendParticles(dust,player.getX()+.68*Math.cos(a),player.getY()+.65+.45*Math.sin(2*a),
                        player.getZ()+.68*Math.sin(a),1,.035,.04,.035,.025);
            }
            return;
        }
    }
}
