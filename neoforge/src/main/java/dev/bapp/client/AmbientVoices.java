package dev.bapp.client;

import dev.bapp.PlushItem;
import dev.bapp.RoleLifecycle;
import dev.bapp.core.VoiceSchedule;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/** Local player only. Never scan inventory, request chunks or send packets. */
final class AmbientVoices {
    private static final Random RANDOM = new Random();
    private static VoiceSchedule schedule = new VoiceSchedule();

    static void reset() {
        schedule = new VoiceSchedule();
    }

    static void played(long now) {
        schedule.played(now);
    }

    private static boolean enabled(Minecraft mc) {
        return mc.player != null
                && mc.player.isAlive()
                && !mc.player.isSpectator()
                && mc.screen == null
                && !mc.isPaused()
                && Feedback.audible()
                && !Feedback.previewing();
    }

    private static String match(ItemStack stack, String action) {
        if (!(stack.getItem() instanceof PlushItem)) {
            return null;
        }
        String role = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return !RoleLifecycle.legacy(role) && Feedback.playable(role, action) ? role : null;
    }

    private static String equipped(LocalPlayer p, String action) {
        String role = match(p.getMainHandItem(), action);
        if (role == null) {
            role = match(p.getOffhandItem(), action);
        }
        return role != null ? role : match(p.getItemBySlot(EquipmentSlot.HEAD), action);
    }

    static void tick(Minecraft mc, long now) {
        if (now % 10 != 0 || !enabled(mc)) {
            return;
        }
        LocalPlayer player = mc.player;
        String enemy = Feedback.EVENTS.get() ? equipped(player, "encounter") : null;
        var rate = Feedback.RATE.get().policy;
        String idle = rate == VoiceSchedule.Rate.OFF ? null : equipped(player, "idle");
        boolean nearby = false;
        if (enemy != null || idle != null) {
            var bounds = player.getBoundingBox().inflate(10);
            for (var mob :
                    player.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    bounds,
                                    m ->
                                            m.isAlive()
                                                    && m.getType().getCategory()
                                                            == MobCategory.MONSTER
                                                    && m.distanceToSqr(player) <= 100
                                                    && !m.isInvisibleTo(player)
                                                    && !player.isAlliedTo(m))) {
                if (player.hasLineOfSight(mob)) {
                    nearby = true;
                    break;
                }
            }
        }
        boolean ready = !player.isUsingItem() && Feedback.canStartVoice();
        boolean encounter = schedule.encounter(now, nearby, ready && enemy != null);
        if (!ready) {
            return;
        }
        boolean daily = schedule.idle(now, idle == null ? VoiceSchedule.Rate.OFF : rate, RANDOM);
        if (encounter && enemy != null) {
            Feedback.automatic(enemy, "encounter");
        } else if (daily && idle != null) {
            Feedback.automatic(idle, "idle");
        }
    }

    static void finished(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof LocalPlayer player)
                || event.getItem().getUseAnimation() != UseAnim.EAT) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (player != mc.player
                || !enabled(mc)
                || !Feedback.EVENTS.get()
                || !Feedback.canStartVoice()) {
            return;
        }
        String scene = "eat";
        String role = equipped(player, scene);
        if (role == null && player.getDeltaMovement().horizontalDistanceSqr() > .0001) {
            scene = "eat_moving";
            role = equipped(player, scene);
        }
        if (role != null && schedule.meal(Feedback.time())) {
            Feedback.automatic(role, scene);
        }
    }
}
