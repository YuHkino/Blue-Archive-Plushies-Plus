package dev.bapp;

import com.mojang.logging.LogUtils;
import dev.bapp.client.Feedback;
import dev.bapp.core.VoiceSchedule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import net.minecraftforge.fml.loading.FMLPaths;

final class TabletPreferences {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("bapp-tablet.properties");
    static final List<String> MODES = List.of("hidden", "short", "full");
    final Set<String> favorites = new TreeSet<>();
    String display = "short";
    boolean dance = true, spin = true, side = true, bond = true, anniversary = true, carried, sent;
    boolean musicParticles = true, pressParticles = true, rescueParticles = true;
    int particleLimit = 12, particleDistance = 24, rescueCount = 16, particleSize = 100;
    int range = 64, full = 128, duration = 100, order = 1;

    static int number(Properties props, String key, int min, int max, int fallback) {
        try {
            return Math.clamp(Integer.parseInt(props.getProperty(key, "")), min, max);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    TabletPreferences() {
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        try (var reader = Files.newBufferedReader(FILE)) {
            var props = new Properties();
            props.load(reader);
            dance = Boolean.parseBoolean(props.getProperty("musicDance", "true"));
            spin = Boolean.parseBoolean(props.getProperty("musicRotation", "true"));
            side = Boolean.parseBoolean(props.getProperty("sideSqueeze", "true"));
            bond = Boolean.parseBoolean(props.getProperty("bondNotices", "true"));
            anniversary = Boolean.parseBoolean(props.getProperty("anniversaryNotices", "true"));
            carried = Boolean.parseBoolean(props.getProperty("partnerCarriedOnly", "false"));
            sent = Boolean.parseBoolean(props.getProperty("partnerSentOnly", "false"));
            musicParticles = Boolean.parseBoolean(props.getProperty("musicParticles", "true"));
            pressParticles = Boolean.parseBoolean(props.getProperty("pressParticles", "true"));
            rescueParticles = Boolean.parseBoolean(props.getProperty("rescueParticles", "true"));
            particleLimit = number(props, "musicParticleLimit", 1, 48, 12);
            particleDistance = number(props, "musicParticleDistance", 4, 64, 24);
            rescueCount = number(props, "rescueParticleCount", 2, 48, 16);
            particleSize = number(props, "particleSizePercent", 50, 200, 100);
            range = number(props, "plushRenderDistance", 16, 128, 64);
            full = number(props, "fullDanceDistance", 8, 128, 128);
            duration = number(props, "noticeDurationPercent", 50, 300, 100);
            order = number(props, "partnerSort", 0, 4, 1);
            Feedback.voices = Boolean.parseBoolean(props.getProperty("voices", "true"));
            Feedback.events = Boolean.parseBoolean(props.getProperty("events", "true"));
            Feedback.captions = Boolean.parseBoolean(props.getProperty("captions", "true"));
            String rate = props.getProperty("rate", "NORMAL");
            for (var value : VoiceSchedule.Rate.values()) {
                if (value.name().equals(rate)) {
                    Feedback.rate = value;
                }
            }
            String level = props.getProperty("volume", "85");
            if (level.matches("[0-9]{1,3}")) {
                Feedback.volume = Math.min(100, Integer.parseInt(level)) / 100f;
            }
            String mode = props.getProperty("display", "short");
            if (MODES.contains(mode)) {
                display = mode;
            }
            for (String role : props.getProperty("favorites", "").split(",")) {
                if (!role.isBlank()) {
                    favorites.add(role);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            LogUtils.getLogger().warn("Unable to load tablet preferences", e);
        }
    }

    boolean save() {
        var props = new Properties();
        props.setProperty("display", display);
        props.setProperty("musicParticles", Boolean.toString(musicParticles));
        props.setProperty("pressParticles", Boolean.toString(pressParticles));
        props.setProperty("rescueParticles", Boolean.toString(rescueParticles));
        props.setProperty("musicParticleLimit", Integer.toString(particleLimit));
        props.setProperty("musicParticleDistance", Integer.toString(particleDistance));
        props.setProperty("rescueParticleCount", Integer.toString(rescueCount));
        props.setProperty("particleSizePercent", Integer.toString(particleSize));
        props.setProperty("musicDance", Boolean.toString(dance));
        props.setProperty("musicRotation", Boolean.toString(spin));
        props.setProperty("sideSqueeze", Boolean.toString(side));
        props.setProperty("bondNotices", Boolean.toString(bond));
        props.setProperty("anniversaryNotices", Boolean.toString(anniversary));
        props.setProperty("partnerCarriedOnly", Boolean.toString(carried));
        props.setProperty("partnerSentOnly", Boolean.toString(sent));
        props.setProperty("plushRenderDistance", Integer.toString(range));
        props.setProperty("fullDanceDistance", Integer.toString(full));
        props.setProperty("noticeDurationPercent", Integer.toString(duration));
        props.setProperty("partnerSort", Integer.toString(order));
        props.setProperty("volume", Integer.toString(Math.round(100 * Feedback.volume)));
        props.setProperty("rate", Feedback.rate.name());
        props.setProperty("captions", Boolean.toString(Feedback.captions));
        props.setProperty("voices", Boolean.toString(Feedback.voices));
        props.setProperty("events", Boolean.toString(Feedback.events));
        props.setProperty("favorites", String.join(",", favorites));
        try (var writer = Files.newBufferedWriter(FILE)) {
            props.store(writer, "BAPP Forge");
            return true;
        } catch (IOException e) {
            LogUtils.getLogger().warn("Unable to save tablet preferences", e);
            return false;
        }
    }
}
