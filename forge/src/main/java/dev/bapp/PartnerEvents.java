package dev.bapp;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;

final class PartnerEvents {
    private PartnerEvents() {}

    private static final Set<PlushEntity> placed = Collections.newSetFromMap(new WeakHashMap<>());

    static void track(PlushEntity doll, boolean active) {
        if (active) {
            placed.add(doll);
        } else {
            placed.remove(doll);
        }
    }

    static void register() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(PartnerCommands::register);
        bus.addListener(EventPriority.LOWEST, PartnerEvents::death);
        bus.addListener(
                (ItemExpireEvent event) -> {
                    if (PartnerRecovery.expiring(event.getEntity(), false)) {
                        event.setCanceled(true);
                    }
                });
        bus.addListener(
                (EntityJoinLevelEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel world
                            && event.getEntity() instanceof ItemFrame frame
                            && Partners.numbered(frame.getItem())) {
                        PartnerLedger.get(world).frame(frame.getUUID(), frame.getItem(), true);
                    }
                });
        bus.addListener(
                (EntityLeaveLevelEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel world
                            && event.getEntity() instanceof ItemFrame frame
                            && Partners.numbered(frame.getItem())) {
                        PartnerLedger.get(world).frame(frame.getUUID(), frame.getItem(), false);
                    }
                });
        bus.addListener(
                (PlayerInteractEvent.EntityInteract event) -> {
                    // Frames do not participate in the Forge location ledger yet.
                    if (event.getTarget() instanceof ItemFrame
                            && Partners.numbered(event.getItemStack())) {
                        event.setCanceled(true);
                    }
                });
        bus.addListener(
                (TickEvent.PlayerTickEvent.Post event) -> {
                    if (event.player instanceof ServerPlayer player
                            && player.isAlive()
                            && !player.isSpectator()) {
                        PartnerBuffs.apply(player);
                        if (player.level().getGameTime() % 20 == 0) {
                            PartnerLife.sample(player);
                            PartnerRecovery.deliver(player);
                        }
                    }
                });
        bus.addListener(
                (ServerAboutToStartEvent event) ->
                        PartnerLedger.preflight(
                                event.getServer()
                                        .getWorldPath(LevelResource.ROOT)
                                        .resolve("data")));
        bus.addListener(
                (ServerStartingEvent event) -> {
                    var world = event.getServer().overworld();
                    PartnerLedger.get(world).verifyParcels(world);
                });
        bus.addListener(
                (TickEvent.ServerTickEvent.Post event) -> {
                    if (event.getServer().getTickCount() % 20 == 0 && !placed.isEmpty()) {
                        for (var doll : placed) {
                            if (!doll.isRemoved()
                                    && doll.getLevel() instanceof ServerLevel world
                                    && world.getServer() == event.getServer()
                                    && doll.validPlacement()) {
                                PartnerLife.nearby(world, doll, doll.copy());
                            }
                        }
                    }
                });
        bus.addListener((ServerStoppedEvent event) -> placed.clear());
    }

    private static void death(LivingDeathEvent event) {
        if (event.isCanceled()
                || !(event.getEntity() instanceof Player player)
                || !(player.level() instanceof ServerLevel)) {
            return;
        }
        if (PartnerRescue.rescue(player, event.getSource())) {
            event.setCanceled(true);
        } else {
            PartnerRecovery.death(player);
        }
    }
}
