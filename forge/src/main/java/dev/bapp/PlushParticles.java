package dev.bapp;

import static dev.bapp.TabletPlatform.PREFERENCES;

import dev.bapp.client.AccentParticle;
import dev.bapp.core.FeedbackPolicy;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Collect visible candidates during rendering, emit once per budget interval on the client tick.
 */
final class PlushParticles {
    private static final Set<PlushEntity> visible = new LinkedHashSet<>();
    private static final List<Particle> live = new ArrayList<>();
    private static boolean sampling;
    private static int cursor;
    private static long ticks;

    static void init(IEventBus bus) {
        bus.addListener(PlushParticles::providers);
        PlushBurst.receive =
                packet -> {
                    if (PREFERENCES.rescueParticles) {
                        AccentParticle.burst(
                                Bapp.STAR.get(),
                                packet.entity(),
                                packet.rgb(),
                                PREFERENCES.rescueCount);
                    }
                };
        var events = MinecraftForge.EVENT_BUS;
        events.addListener((TickEvent.ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        events.addListener(
                (LevelEvent.Unload e) -> {
                    if (e.getLevel().isClientSide()) reset();
                });
    }

    private static void providers(RegisterParticleProvidersEvent registry) {
        registry.registerSpriteSet(
                Bapp.NOTE.get(),
                sprites ->
                        (type, level, x, y, z, vx, vy, vz) ->
                                new AccentParticle(
                                        level,
                                        x,
                                        y,
                                        z,
                                        vx,
                                        vy,
                                        vz,
                                        sprites,
                                        false,
                                        PREFERENCES.particleSize / 100f));
        registry.registerSpriteSet(
                Bapp.STAR.get(),
                sprites ->
                        (type, level, x, y, z, vx, vy, vz) ->
                                new AccentParticle(
                                        level,
                                        x,
                                        y,
                                        z,
                                        vx,
                                        vy,
                                        vz,
                                        sprites,
                                        true,
                                        PREFERENCES.particleSize / 100f));
    }

    private static void reset() {
        visible.clear();
        live.clear();
        sampling = false;
        cursor = 0;
        ticks = 0;
    }

    private static boolean active(PlushEntity doll) {
        return doll.press().holding() && PREFERENCES.pressParticles
                || PREFERENCES.dance
                        && PREFERENCES.musicParticles
                        && !doll.pinned()
                        && doll.clock.beat() > 0
                        && doll.clock.stop() < 0;
    }

    static void observe(PlushEntity doll) {
        if (!sampling || !active(doll)) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (!mc.isPaused()
                && doll.getBlockPos()
                        .closerToCenterThan(
                                mc.gameRenderer.getMainCamera().getPosition(),
                                PREFERENCES.particleDistance)) {
            visible.add(doll);
        }
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            visible.clear();
            return;
        }
        int interval =
                switch (mc.options.particles().get()) {
                    case MINIMAL -> 0;
                    case DECREASED -> 2;
                    default -> 1;
                };
        live.removeIf(p -> !p.isAlive());
        var density = FeedbackPolicy.Density.STANDARD;
        int limit = PREFERENCES.particleLimit;
        ticks++;
        sampling = density.allowance(ticks + 1, interval, live.size(), limit) > 0;
        if (!visible.isEmpty() && density.allowance(ticks, interval, live.size(), limit) > 0) {
            int index = Math.floorMod(cursor, visible.size());
            for (var doll : visible) {
                if (index-- > 0) {
                    continue;
                }
                cursor++;
                if (!doll.isRemoved() && doll.getLevel() == mc.level && active(doll)) {
                    emit(mc, doll);
                }
                break;
            }
        }
        visible.clear();
    }

    private static void emit(Minecraft mc, PlushEntity doll) {
        var world = mc.level;
        var rng = world.random;
        var pos = doll.getBlockPos();
        boolean star = (PREFERENCES.pressParticles && doll.press().holding()) || cursor % 3 == 0;
        double y =
                pos.getY()
                        + .85
                        + rng.nextDouble() * .3
                        - (doll.getBlockState().getValue(PlushBlock.LOWERED) ? .5 : 0);
        var particle =
                mc.particleEngine.createParticle(
                        star ? Bapp.STAR.get() : Bapp.NOTE.get(),
                        pos.getX() + .5 + (rng.nextBoolean() ? .45 : -.45),
                        y,
                        pos.getZ() + rng.nextDouble(),
                        0,
                        .022,
                        0);
        if (particle != null) {
            var id = BuiltInRegistries.BLOCK.getKey(doll.getBlockState().getBlock());
            AccentParticle.tint(particle, Bapp.COLORS.getOrDefault(id.getPath(), 0xffffff));
            live.add(particle);
        }
    }
}
