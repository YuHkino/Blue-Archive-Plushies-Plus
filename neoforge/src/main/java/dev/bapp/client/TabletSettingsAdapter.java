package dev.bapp.client;

import dev.bapp.Companions;
import dev.bapp.client.TabletSettingsDefinition.Binding;
import net.neoforged.neoforge.common.ModConfigSpec;

final class TabletSettingsAdapter {
    private static <T> Binding<T> bind(ModConfigSpec.ConfigValue<T> config) {
        return new Binding<>(
                config::get,
                value -> {
                    config.set(value);
                    config.save();
                });
    }

    private static Binding<Integer> percent(ModConfigSpec.DoubleValue config) {
        return new Binding<>(
                () -> (int) Math.round(config.get() * 100),
                value -> {
                    config.set(value / 100.);
                    config.save();
                });
    }

    final Binding<Boolean> musicDance = bind(Feedback.DANCE);
    final Binding<Boolean> musicRotation = bind(Feedback.SPIN);
    final Binding<Boolean> sideSqueeze = bind(Feedback.SIDE);
    final Binding<Integer> plushRenderDistance = bind(Feedback.RANGE);
    final Binding<Integer> fullDanceDistance = bind(Feedback.FULL_DISTANCE);
    final Binding<Boolean> bondNotices = bind(Feedback.BOND_NOTICES);
    final Binding<Boolean> anniversaryNotices = bind(Feedback.ANNIVERSARIES);
    final Binding<Integer> noticeDuration = percent(Feedback.DURATION);
    final Binding<Boolean> partnerCarriedOnly = bind(Feedback.CARRIED);
    final Binding<Boolean> partnerSentOnly = bind(Feedback.SENT);
    final Binding<Boolean> musicParticles = bind(Feedback.MUSIC);
    final Binding<Integer> musicParticleLimit = bind(Feedback.LIMIT);
    final Binding<Integer> musicParticleDistance = bind(Feedback.DISTANCE);
    final Binding<Boolean> rescueParticles = bind(Feedback.RESCUE);
    final Binding<Integer> rescueParticleCount = bind(Feedback.RESCUE_COUNT);
    final Binding<Integer> particleSize = percent(Feedback.SIZE);
    final Binding<Boolean> voiceEvents = bind(Feedback.EVENTS);
    final Binding<Integer> voiceVolume = percent(Feedback.VOLUME);
    final Binding<Feedback.SerialDisplay> partnerSerialDisplay = bind(Feedback.SERIAL_DISPLAY);
    final Binding<Companions.Order> partnerSort = bind(Feedback.SORT);
    final Binding<Feedback.Frequency> voiceRate = bind(Feedback.RATE);
    final Binding<Boolean> voiceCaptions = bind(Feedback.CAPTIONS);
    final Binding<Boolean> voices = bind(Feedback.VOICES);
}
