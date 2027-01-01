package dev.bapp.client;

import com.mojang.logging.LogUtils;
import dev.bapp.Bapp;
import dev.bapp.RoleLifecycle;
import dev.bapp.StudentCatalog;
import dev.bapp.core.VoiceSchedule;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;

/** Local sound manager only. No server catalogue, no network requests for clips. */
public final class Feedback {
    private static final Map<String, List<String>> pools = new HashMap<>();
    private static SoundInstance preview;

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
        preview =
                SimpleSoundInstance.forUI(
                        SoundEvent.createVariableRangeEvent(id(line.sound())), 1, volume);
        Minecraft.getInstance().getSoundManager().play(preview);
        return true;
    }

    public static float volume = .85f;
    public static boolean voices = true, events = true, captions = true;

    static boolean captionsEnabled() {
        return captions;
    }

    public static VoiceSchedule.Rate rate = VoiceSchedule.Rate.NORMAL;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID, path);
    }

    static List<String> clips(String role, String action) {
        return pools.getOrDefault(role + "/" + action, List.of());
    }

    public static void reload(ResourceManager manager) {
        stopPreview();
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
                LogUtils.getLogger().warn("Ignoring invalid voice pool {}", file, error);
            }
        }
    }

    public static void stop() {
        stopPreview();
    }

    private static boolean available(String clip) {
        return Minecraft.getInstance().getSoundManager().getSoundEvent(id(clip)) != null;
    }
}
