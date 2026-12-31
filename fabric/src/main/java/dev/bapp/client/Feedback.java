package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.core.*;
import java.io.IOException;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;

/** Local sound manager only. No server catalogue, no network requests for clips. */
public final class Feedback {
    private static final Map<String, List<String>> pools = new HashMap<>();
    private static final Random random = new Random();
    private static FeedbackPolicy policy = new FeedbackPolicy();
    private static VoiceSchedule schedule = new VoiceSchedule();
    private static SoundInstance playing, preview;

    public static int revision() {
        return StudentResources.revision;
    }

    public static StudentCatalog.Profile profile(String role) {
        return StudentResources.profile(role, Patterns.student(role));
    }

    public static List<StudentCatalog.Line> library(String role, boolean collected) {
        return StudentResources.lines(role, Patterns.student(role), collected);
    }

    public static boolean previewing() {
        return preview != null && Minecraft.getInstance().getSoundManager().isActive(preview);
    }

    public static void stopPreview() {
        if (preview != null) {
            Minecraft.getInstance().getSoundManager().stop(preview);
        }
        preview = null;
    }

    static boolean audible() {
        return voices && volume > 0;
    }

    public static boolean audition(StudentCatalog.Line line) {
        stopPreview();
        if (!audible() || !available(line.sound())) {
            return false;
        }
        stop();
        preview =
                SimpleSoundInstance.forUI(
                        SoundEvent.createVariableRangeEvent(id(line.sound())), 1, volume);
        Minecraft.getInstance().getSoundManager().play(preview);
        return true;
    }

    private static long ticks;
    private static LocalPlayer listener;
    public static float volume = .85f;
    public static boolean voices = true, events = true, captions = true;

    static boolean captionsEnabled() {
        return captions;
    }

    public static VoiceSchedule.Rate rate = VoiceSchedule.Rate.NORMAL;

    public static void init() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(
                        new SimpleSynchronousResourceReloadListener() {
                            public ResourceLocation getFabricId() {
                                return id("voice_bank");
                            }

                            public void onResourceManagerReload(ResourceManager manager) {
                                Feedback.reload(manager);
                            }
                        });
        ClientPlayNetworking.registerGlobalReceiver(
                VoiceCue.TYPE, (cue, ctx) -> play(cue.role(), cue.scene()));
        ClientTickEvents.END_CLIENT_TICK.register(Feedback::tick);
        HudRenderCallback.EVENT.register((g, t) -> VoiceCaptions.render(g));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID, path);
    }

    static List<String> clips(String role, String action) {
        return pools.getOrDefault(role + "/" + action, List.of());
    }

    private static void reset() {
        stop();
        policy = new FeedbackPolicy();
        schedule = new VoiceSchedule();
    }

    private static void reload(ResourceManager manager) {
        reset();
        StudentResources.reload(manager);
        pools.clear();
        for (String role : RoleLifecycle.designs()) {
            var file = id("voices/" + role + ".json");
            var resource = manager.getResource(file);
            if (resource.isEmpty()) {
                continue;
            }
            try (var in = resource.get().open()) {
                StudentCatalog.pools(StudentCatalog.read(in))
                        .forEach((action, clips) -> pools.put(role + "/" + action, clips));
            } catch (IOException | RuntimeException error) {
                com.mojang.logging.LogUtils.getLogger()
                        .warn("Ignoring invalid voice pool {}", file, error);
            }
        }
    }

    public static void stop() {
        stopPreview();
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
        }
        playing = null;
        VoiceCaptions.clear();
    }

    private static boolean available(String clip) {
        return Minecraft.getInstance().getSoundManager().getSoundEvent(id(clip)) != null;
    }

    private static void play(String role, String scene) {
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || !RoleLifecycle.interactive(role)
                || !StudentCatalog.ACTIONS.contains(scene)) {
            return;
        }
        if (scene.equals("rescue")) {
            stop();
            mc.gameRenderer.displayItemActivation(
                    new ItemStack(BuiltInRegistries.ITEM.get(id(role))));
        }
        if (!audible() || previewing()) {
            return;
        }
        var sounds = mc.getSoundManager();
        var bank = clips(role, scene).stream().filter(Feedback::available).toList();
        var candidate = new FeedbackPolicy.Candidate(scene, false, 0, 0, bank);
        policy.choose(ticks, playing != null && sounds.isActive(playing), List.of(candidate))
                .ifPresent(
                        choice -> {
                            playing =
                                    SimpleSoundInstance.forUI(
                                            SoundEvent.createVariableRangeEvent(id(choice.clip())),
                                            1,
                                            volume);
                            sounds.play(playing);
                            VoiceCaptions.start(role, choice.clip(), playing);
                            policy.started(ticks, choice);
                            schedule.played(ticks);
                        });
    }

    private static String equipped(LocalPlayer p, String action) {
        for (var slot :
                List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD)) {
            var stack = p.getItemBySlot(slot);
            if (!(stack.getItem() instanceof PlushItem)) {
                continue;
            }
            var role = Motions.target(stack);
            if (clips(role, action).stream().anyMatch(Feedback::available)) {
                return role;
            }
        }
        return null;
    }

    private static boolean ready(Minecraft mc) {
        return !pools.isEmpty()
                && audible()
                && mc.screen == null
                && mc.player != null
                && mc.player.isAlive()
                && !mc.isPaused()
                && !mc.player.isSpectator();
    }

    private static boolean free(Minecraft mc) {
        return policy.allow(
                ticks, playing != null && mc.getSoundManager().isActive(playing), false);
    }

    private static void tick(Minecraft mc) {
        if (listener != mc.player) {
            reset();
            listener = mc.player;
        }
        VoiceCaptions.tick(mc);
        if (mc.isPaused() || ++ticks % 10 != 0 || !ready(mc)) {
            return;
        }
        var p = mc.player;
        var enemy = events ? equipped(p, "encounter") : null;
        var idle = rate == VoiceSchedule.Rate.OFF ? null : equipped(p, "idle");
        boolean nearby = false;
        if (enemy != null || idle != null) {
            for (var mob :
                    p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(10),
                                    m ->
                                            m.isAlive()
                                                    && m.getType().getCategory()
                                                            == MobCategory.MONSTER
                                                    && m.distanceToSqr(p) <= 100
                                                    && !m.isInvisibleTo(p)
                                                    && !p.isAlliedTo(m))) {
                if (p.hasLineOfSight(mob)) {
                    nearby = true;
                    break;
                }
            }
        }
        boolean ready = free(mc) && !p.isUsingItem();
        boolean encounter = schedule.encounter(ticks, nearby, ready && enemy != null);
        if (!ready) {
            return;
        }
        if (encounter) {
            play(enemy, "encounter");
        } else if (schedule.idle(ticks, idle == null ? VoiceSchedule.Rate.OFF : rate, random)) {
            play(idle, "idle");
        }
    }

    public static void meal(LocalPlayer p) {
        var mc = Minecraft.getInstance();
        if (p != mc.player || !events || !ready(mc) || !free(mc)) {
            return;
        }
        String scene = "eat";
        String role = equipped(p, scene);
        if (role == null && p.getDeltaMovement().horizontalDistanceSqr() > .0001) {
            scene = "eat_moving";
            role = equipped(p, scene);
        }
        if (role != null && schedule.meal(ticks)) {
            play(role, scene);
        }
    }
}
