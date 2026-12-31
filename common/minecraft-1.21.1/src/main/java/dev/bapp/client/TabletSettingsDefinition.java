package dev.bapp.client;

import dev.bapp.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Common order, translation keys, units and bounds for both loaders. */
public final class TabletSettingsDefinition {
    private TabletSettingsDefinition() {}

    public record Binding<T>(Supplier<T> get, Consumer<T> set) {}

    static void register(TabletSettingsScreen screen) {
        var settings = new TabletSettingsAdapter();
        screen.toggle("configuration.musicDance", settings.musicDance);
        screen.toggle("configuration.musicRotation", settings.musicRotation);
        screen.toggle("configuration.sideSqueeze", settings.sideSqueeze);
        screen.number("plushRenderDistance", settings.plushRenderDistance, 16, 128, 16, "");
        screen.number("fullDanceDistance", settings.fullDanceDistance, 8, 128, 8, "");
        screen.toggle("configuration.bondNotices", settings.bondNotices);
        screen.toggle("configuration.anniversaryNotices", settings.anniversaryNotices);
        screen.number("noticeDuration", settings.noticeDuration, 50, 300, 25, "%");
        screen.toggle("configuration.partnerCarriedOnly", settings.partnerCarriedOnly);
        screen.toggle("configuration.partnerSentOnly", settings.partnerSentOnly);
        screen.toggle("configuration.musicParticles", settings.musicParticles);
        screen.number("musicParticleLimit", settings.musicParticleLimit, 1, 48, 1, "");
        screen.number("musicParticleDistance", settings.musicParticleDistance, 4, 64, 4, "");
        screen.toggle("configuration.rescueParticles", settings.rescueParticles);
        screen.number("rescueParticleCount", settings.rescueParticleCount, 2, 48, 2, "");
        screen.number("particleSize", settings.particleSize, 50, 200, 10, "%");
        screen.toggle("configuration.voiceEvents", settings.voiceEvents);
        screen.number("voiceVolume", settings.voiceVolume, 0, 100, 10, "%");
        screen.cycle(
                "partnerSerialDisplay",
                "configuration.serialDisplay.",
                settings.partnerSerialDisplay);
        screen.cycle("partnerSort", "album.order.", settings.partnerSort);
        screen.cycle("voiceRate", "configuration.voiceRate.", settings.voiceRate);
        screen.toggle("configuration.voiceCaptions", settings.voiceCaptions);
        screen.toggle("configuration.voices", settings.voices);
        TabletPlatform.addPlatformSettings(screen);
    }
}
