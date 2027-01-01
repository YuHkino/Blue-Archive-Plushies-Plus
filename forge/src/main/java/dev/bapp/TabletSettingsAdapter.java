package dev.bapp;

import dev.bapp.client.Feedback;
import dev.bapp.client.TabletSettingsDefinition.Binding;
import dev.bapp.core.VoiceSchedule;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class TabletSettingsAdapter {
    private final TabletPreferences prefs = TabletPlatform.PREFERENCES;

    private static <T> Binding<T> bind(Supplier<T> get, Consumer<T> set) {
        return new Binding<>(
                get,
                value -> {
                    set.accept(value);
                    TabletPlatform.save();
                });
    }

    public final Binding<Boolean> musicDance =
            bind(() -> prefs.dance, value -> prefs.dance = value);
    public final Binding<Boolean> musicRotation =
            bind(() -> prefs.spin, value -> prefs.spin = value);
    public final Binding<Boolean> sideSqueeze = bind(() -> prefs.side, value -> prefs.side = value);
    public final Binding<Integer> plushRenderDistance =
            bind(() -> prefs.range, value -> prefs.range = value);
    public final Binding<Integer> fullDanceDistance =
            bind(() -> prefs.full, value -> prefs.full = value);
    public final Binding<Boolean> bondNotices = bind(() -> prefs.bond, value -> prefs.bond = value);
    public final Binding<Boolean> anniversaryNotices =
            bind(() -> prefs.anniversary, value -> prefs.anniversary = value);
    public final Binding<Integer> noticeDuration =
            bind(() -> prefs.duration, value -> prefs.duration = value);
    public final Binding<Boolean> partnerCarriedOnly =
            bind(() -> prefs.carried, value -> prefs.carried = value);
    public final Binding<Boolean> partnerSentOnly =
            bind(() -> prefs.sent, value -> prefs.sent = value);
    public final Binding<Boolean> musicParticles =
            bind(() -> prefs.musicParticles, value -> prefs.musicParticles = value);
    public final Binding<Integer> musicParticleLimit =
            bind(() -> prefs.particleLimit, value -> prefs.particleLimit = value);
    public final Binding<Integer> musicParticleDistance =
            bind(() -> prefs.particleDistance, value -> prefs.particleDistance = value);
    public final Binding<Boolean> rescueParticles =
            bind(() -> prefs.rescueParticles, value -> prefs.rescueParticles = value);
    public final Binding<Integer> rescueParticleCount =
            bind(() -> prefs.rescueCount, value -> prefs.rescueCount = value);
    public final Binding<Integer> particleSize =
            bind(() -> prefs.particleSize, value -> prefs.particleSize = value);
    public final Binding<Boolean> voiceEvents =
            bind(() -> Feedback.events, value -> Feedback.events = value);
    public final Binding<Integer> voiceVolume =
            bind(
                    () -> Math.round(Feedback.volume * 100),
                    value -> {
                        Feedback.volume = value / 100f;
                        Feedback.stop();
                    });
    public final Binding<TabletRequests.Display> partnerSerialDisplay =
            bind(
                    TabletPlatform::display,
                    value -> prefs.display = value.name().toLowerCase(Locale.ROOT));
    public final Binding<TabletRequests.Order> partnerSort =
            bind(TabletPlatform::order, value -> prefs.order = value.ordinal() + 1);
    public final Binding<VoiceSchedule.Rate> voiceRate =
            bind(() -> Feedback.rate, value -> Feedback.rate = value);
    public final Binding<Boolean> voiceCaptions =
            bind(() -> Feedback.captions, value -> Feedback.captions = value);
    public final Binding<Boolean> voices =
            bind(
                    () -> Feedback.voices,
                    value -> {
                        Feedback.voices = value;
                        if (!value) {
                            Feedback.stop();
                        }
                    });
}
