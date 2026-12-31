package dev.bapp.client;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import dev.bapp.*;
import dev.bapp.RoleLifecycle;
import dev.bapp.core.FeedbackPolicy;
import dev.bapp.core.VoiceSchedule;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

final class Feedback {
    private static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    static final ModConfigSpec.BooleanValue DANCE = CONFIG.define("musicDance", true);
    static final ModConfigSpec.BooleanValue SPIN = CONFIG.define("musicRotation", true);
    static final ModConfigSpec.BooleanValue SIDE = CONFIG.define("sideSqueeze", true);
    static final ModConfigSpec.IntValue RANGE =
            CONFIG.defineInRange("plushRenderDistance", 64, 16, 128);
    static final ModConfigSpec.IntValue FULL_DISTANCE =
            CONFIG.defineInRange("fullDanceDistance", 128, 8, 128);
    static final ModConfigSpec.BooleanValue BOND_NOTICES = CONFIG.define("bondNotices", true);
    static final ModConfigSpec.BooleanValue ANNIVERSARIES =
            CONFIG.define("anniversaryNotices", true);
    static final ModConfigSpec.DoubleValue DURATION =
            CONFIG.defineInRange("noticeDuration", 1., .5, 3.);
    static final ModConfigSpec.EnumValue<Companions.Order> SORT =
            CONFIG.defineEnum("partnerSort", Companions.Order.RECENT);
    static final ModConfigSpec.BooleanValue CARRIED = CONFIG.define("partnerCarriedOnly", false);
    static final ModConfigSpec.BooleanValue SENT = CONFIG.define("partnerSentOnly", false);

    enum SerialDisplay implements TranslatableEnum {
        HIDDEN,
        SHORT,
        FULL;

        public Component getTranslatedName() {
            return Component.translatable(
                    Bapp.ID + ".configuration.serialDisplay." + name().toLowerCase(Locale.ROOT));
        }
    }

    static final ModConfigSpec.EnumValue<SerialDisplay> SERIAL_DISPLAY =
            CONFIG.defineEnum("partnerSerialDisplay", SerialDisplay.SHORT);
    static final ModConfigSpec.BooleanValue LOCATE_EFFECT =
            CONFIG.define("companionLocateEffect", true);
    static final ModConfigSpec.BooleanValue LOCATE_HUD = CONFIG.define("companionLocateHud", true);
    static final ModConfigSpec.BooleanValue RESCUE = CONFIG.define("rescueParticles", true);
    static final ModConfigSpec.IntValue RESCUE_COUNT =
            CONFIG.defineInRange("rescueParticleCount", 16, 2, 48);

    enum Density implements TranslatableEnum {
        LIGHT,
        STANDARD,
        LIVELY;
        final FeedbackPolicy.Density policy = FeedbackPolicy.Density.valueOf(name());

        public Component getTranslatedName() {
            return Component.translatable(
                    Bapp.ID + ".configuration.density." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final ModConfigSpec.EnumValue<Density> DENSITY =
            CONFIG.defineEnum("musicParticleDensity", Density.STANDARD);
    static final ModConfigSpec.IntValue LIMIT =
            CONFIG.defineInRange("musicParticleLimit", 12, 1, 48);
    static final ModConfigSpec.IntValue DISTANCE =
            CONFIG.defineInRange("musicParticleDistance", 24, 4, 64);
    static final ModConfigSpec.DoubleValue SIZE = CONFIG.defineInRange("particleSize", 1., .5, 2.);
    static final ModConfigSpec.ConfigValue<List<? extends String>> FAVORITES =
            CONFIG.defineListAllowEmpty(
                    "favorites",
                    List.<String>of(),
                    () -> "hoshino",
                    v -> v instanceof String s && s.matches("[a-z0-9_-]+"));
    static final ModConfigSpec.BooleanValue VOICES = CONFIG.define("voices", true);

    enum Frequency implements TranslatableEnum {
        OFF,
        RARE,
        NORMAL,
        FREQUENT;
        final VoiceSchedule.Rate policy = VoiceSchedule.Rate.valueOf(name());

        public Component getTranslatedName() {
            return Component.translatable(
                    Bapp.ID + ".configuration.voiceRate." + name().toLowerCase(Locale.ROOT));
        }
    }

    static final ModConfigSpec.EnumValue<Frequency> RATE =
            CONFIG.defineEnum("voiceRate", Frequency.NORMAL);
    static final ModConfigSpec.BooleanValue CAPTIONS = CONFIG.define("voiceCaptions", true);
    static final ModConfigSpec.BooleanValue EVENTS = CONFIG.define("voiceEvents", true);
    static final ModConfigSpec.BooleanValue MUSIC = CONFIG.define("musicParticles", true);
    static final ModConfigSpec.DoubleValue VOLUME =
            CONFIG.defineInRange("voiceVolume", .85, 0., 1.);
    private static final Map<String, List<String>> pools = new HashMap<>();
    private static FeedbackPolicy policy = new FeedbackPolicy();
    private static final Map<BlockPos, PlushEntity> visible = new LinkedHashMap<>();
    private static final List<PlushEntity> candidates = new ArrayList<>();
    private static final List<Particle> live = new ArrayList<>();
    private static ClientLevel world;
    private static SoundInstance playing;
    private static long ticks;
    private static int cursor;
    private static boolean sampling;

    static void init(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CONFIG.build());
        Cue.receive = Feedback::cue;
        RescueBurst.receive =
                packet -> {
                    if (RESCUE.get()) {
                        AccentParticle.burst(
                                Bapp.STAR.get(), packet.entity(), packet.rgb(), RESCUE_COUNT.get());
                    }
                };
    }

    private static SoundInstance preview;

    static List<String> clips(String id, String action) {
        return pools.getOrDefault(id + "/" + action, List.of());
    }

    static boolean captionsEnabled() {
        return CAPTIONS.get();
    }

    private static void stopVoice() {
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
        }
        playing = null;
        VoiceCaptions.clear();
    }

    static boolean audible() {
        return VOICES.get() && VOLUME.get() > 0;
    }

    static boolean canStartVoice() {
        return policy.allow(
                ticks,
                playing != null && Minecraft.getInstance().getSoundManager().isActive(playing),
                false);
    }

    static boolean playable(String role, String action) {
        var sounds = Minecraft.getInstance().getSoundManager();
        for (String clip : clips(role, action)) {
            if (sounds.getSoundEvent(ResourceLocation.fromNamespaceAndPath(Bapp.ID, clip))
                    != null) {
                return true;
            }
        }
        return false;
    }

    static boolean previewing() {
        return preview != null && Minecraft.getInstance().getSoundManager().isActive(preview);
    }

    static void stopPreview() {
        if (preview != null) {
            Minecraft.getInstance().getSoundManager().stop(preview);
        }
        preview = null;
    }

    static boolean audition(String path) {
        stopPreview();
        if (!audible()) {
            return false;
        }
        var id = ResourceLocation.tryBuild(Bapp.ID, path);
        var sounds = Minecraft.getInstance().getSoundManager();
        if (id == null || sounds.getSoundEvent(id) == null) {
            return false;
        }
        stopVoice();
        preview =
                SimpleSoundInstance.forUI(
                        SoundEvent.createVariableRangeEvent(id), 1f, VOLUME.get().floatValue());
        sounds.play(preview);
        return true;
    }

    static void reload(ResourceManager manager) {
        stopPreview();
        stopVoice();
        StudentResources.reload(manager);
        pools.clear();
        AmbientVoices.reset();
        policy = new FeedbackPolicy();
        // One file per model lets optional packs override individual outfits.
        for (String doll : Bapp.PLUSHIES.keySet()) {
            var file = ResourceLocation.fromNamespaceAndPath(Bapp.ID, "voices/" + doll + ".json");
            var resource = manager.getResource(file);
            if (resource.isEmpty()) {
                continue;
            }
            try (var stream = resource.get().open()) {
                var clips = StudentCatalog.pools(StudentCatalog.read(stream));
                clips.forEach((action, values) -> pools.put(doll + "/" + action, values));
            } catch (IOException | RuntimeException ex) {
                LogUtils.getLogger().warn("Cannot read {}", file, ex);
            }
        }
    }

    static long time() {
        return ticks;
    }

    static void automatic(String role, String action) {
        cue(new Cue(role, action));
    }

    private static void cue(Cue cue) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null
                || !Bapp.PLUSHIES.containsKey(cue.doll())
                || RoleLifecycle.legacy(cue.doll())) {
            return;
        }
        boolean rescue = cue.action().equals("rescue");
        var sounds = mc.getSoundManager();
        if (rescue) {
            stopPreview();
        } else if (previewing()) {
            return;
        }
        if (!policy.allow(ticks, playing != null && sounds.isActive(playing), rescue)) {
            return;
        }
        if (rescue) {
            mc.gameRenderer.displayItemActivation(
                    new ItemStack(Bapp.PLUSHIES.get(cue.doll()).get()));
            stopVoice();
        }
        String key = cue.doll() + "/" + cue.action();
        var bank = pools.get(key);
        if (!VOICES.get() || bank == null || VOLUME.get() == 0) {
            return;
        }
        var available =
                bank.stream()
                        .filter(
                                clip ->
                                        sounds.getSoundEvent(
                                                        ResourceLocation.fromNamespaceAndPath(
                                                                Bapp.ID, clip))
                                                != null)
                        .toList();
        var candidate = new FeedbackPolicy.Candidate(cue.action(), false, 0, 0, available);
        policy.choose(ticks, false, List.of(candidate))
                .ifPresent(
                        choice -> {
                            var id = ResourceLocation.fromNamespaceAndPath(Bapp.ID, choice.clip());
                            playing =
                                    SimpleSoundInstance.forUI(
                                            SoundEvent.createVariableRangeEvent(id),
                                            1f,
                                            VOLUME.get().floatValue());
                            sounds.play(playing);
                            VoiceCaptions.start(cue.doll(), choice.clip(), playing);
                            policy.started(ticks, choice);
                            AmbientVoices.played(ticks);
                        });
    }

    static void observe(PlushEntity entity) {
        if (!sampling || entity.clock().beat() <= 0 || entity.clock().stop() >= 0) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player != null
                && entity.getBlockPos().closerToCenterThan(player.position(), DISTANCE.get())) {
            visible.put(entity.getBlockPos(), entity);
        }
    }

    static void tick(Minecraft mc) {
        if (preview != null && (world != mc.level || !audible())) {
            stopPreview();
        }
        if (world != mc.level) {
            stopVoice();
            AmbientVoices.reset();
            world = mc.level;
            policy = new FeedbackPolicy();
            visible.clear();
            cursor = 0;
            sampling = false;
            live.clear();
        }
        if (world == null || mc.isPaused()) {
            return;
        }
        if (playing != null && !audible()) {
            stopVoice();
        }
        VoiceCaptions.tick(mc);
        ticks++;
        AmbientVoices.tick(mc, ticks);
        live.removeIf(p -> !p.isAlive());
        // Share a single budget across the entire view, even with overlapping music sources.
        int interval =
                switch (mc.options.particles().get()) {
                    case ALL -> 1;
                    case DECREASED -> 2;
                    case MINIMAL -> 0;
                };
        if (!MUSIC.get() || !DANCE.get()) {
            interval = 0;
        }
        var density = DENSITY.get().policy;
        sampling = density.allowance(ticks + 1, interval, live.size(), LIMIT.get()) > 0;
        int count = density.allowance(ticks, interval, live.size(), LIMIT.get());
        if (count > 0 && mc.player != null && !visible.isEmpty()) {
            int radius = DISTANCE.get();
            for (var target : visible.values()) {
                if (!target.isRemoved()
                        && !target.pinned()
                        && target.clock().beat() > 0
                        && target.clock().stop() < 0
                        && target.getBlockPos().closerToCenterThan(mc.player.position(), radius)) {
                    candidates.add(target);
                }
            }
            for (int i = 0; i < Math.min(count, candidates.size()); i++) {
                var target = candidates.get(Math.floorMod(cursor++, candidates.size()));
                var pos = target.getBlockPos();
                var rng = world.random;
                int color =
                        Bapp.COLORS.get(
                                BuiltInRegistries.BLOCK
                                        .getKey(target.getBlockState().getBlock())
                                        .getPath());
                ParticleOptions type = cursor % 3 == 0 ? Bapp.STAR.get() : Bapp.NOTE.get();
                double y =
                        pos.getY()
                                + .85
                                + rng.nextDouble() * .3
                                - (target.getBlockState().getValue(PlushBlock.LOWERED) ? .5 : 0);
                var particle =
                        mc.particleEngine.createParticle(
                                type,
                                pos.getX() + .5 + (rng.nextBoolean() ? .45 : -.45),
                                y,
                                pos.getZ() + rng.nextDouble(),
                                0,
                                .022,
                                0);
                if (particle != null) {
                    AccentParticle.tint(particle, color);
                    live.add(particle);
                }
            }
            candidates.clear();
        }
        visible.clear();
    }
}
