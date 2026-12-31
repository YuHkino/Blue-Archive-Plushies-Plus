package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.TabletRequests.*;
import java.util.*;
import net.minecraft.network.chat.Component;

/** Bind the shared tablet to NeoForge packets and client preferences. */
final class TabletPlatform {
    static final boolean ARCHIVE = false, ADOPT_NUMBERED = true;
    static final int COLORS = 4;

    static List<Component> statistics(net.minecraft.nbt.CompoundTag row) {
        return List.of();
    }

    static final int PARTNERS = 64, MAIL = 128;

    static void open(TabletItem.Progress p) {
        TabletScreen.open(p.view());
    }

    static Collection<? extends String> favorites() {
        return Feedback.FAVORITES.get();
    }

    static void favorites(Set<String> ids) {
        Feedback.FAVORITES.set(List.copyOf(ids));
        Feedback.FAVORITES.save();
    }

    static SewingCosts.Cost cost(String id) {
        return CostSync.clientBook().forId(id);
    }

    static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect(String id) {
        return HeldBuffs.forDoll(id).effect();
    }

    static boolean special(String id) {
        return VariantUnlocks.special(id);
    }

    static Component hint(String id) {
        return VariantUnlocks.hint(id);
    }

    static boolean audition(StudentCatalog.Line line) {
        return Feedback.audition(line.sound());
    }

    static Order order() {
        return Order.valueOf(Feedback.SORT.get().name());
    }

    static boolean carried() {
        return Feedback.CARRIED.get();
    }

    static boolean sent() {
        return Feedback.SENT.get();
    }

    static Display display() {
        return Display.valueOf(Feedback.SERIAL_DISPLAY.get().name());
    }

    static void anniversary(String role, String serial, int day) {
        HudNotice.anniversary(role, serial, day);
    }

    static void locate(UUID id) {
        new CompanionLocate(id).submit();
    }

    static void manage(Management m) {
        new PartnerDelete(m.action(), m.serial(), m.ticket(), m.request()).submit();
    }

    static void reply(PartnerDelete r) {
        PartnerPage.deleteReply(r.intent());
    }

    static void query(Query q) {
        new TabletAction.PartnerQuery(
                        q.text(),
                        q.roles(),
                        q.order(),
                        q.carried(),
                        q.sent(),
                        q.page(),
                        q.request())
                .submit();
    }

    static void mail(Mail m) {
        new TabletAction(m.action(), m.ticket(), m.target(), m.message(), m.color(), m.request())
                .submit();
    }

    public static void settings(TabletSettingsScreen screen) {
        screen.toggle(
                "configuration.musicDance",
                Feedback.DANCE::get,
                value -> {
                    Feedback.DANCE.set(value);
                    Feedback.DANCE.save();
                });
        screen.toggle(
                "configuration.musicRotation",
                Feedback.SPIN::get,
                value -> {
                    Feedback.SPIN.set(value);
                    Feedback.SPIN.save();
                });
        screen.toggle(
                "configuration.sideSqueeze",
                Feedback.SIDE::get,
                value -> {
                    Feedback.SIDE.set(value);
                    Feedback.SIDE.save();
                });
        screen.number(
                "plushRenderDistance",
                Feedback.RANGE::get,
                value -> {
                    Feedback.RANGE.set(value);
                    Feedback.RANGE.save();
                },
                16,
                128,
                16,
                "");
        screen.number(
                "fullDanceDistance",
                Feedback.FULL_DISTANCE::get,
                value -> {
                    Feedback.FULL_DISTANCE.set(value);
                    Feedback.FULL_DISTANCE.save();
                },
                8,
                128,
                8,
                "");
        screen.toggle(
                "configuration.bondNotices",
                Feedback.BOND_NOTICES::get,
                value -> {
                    Feedback.BOND_NOTICES.set(value);
                    Feedback.BOND_NOTICES.save();
                });
        screen.toggle(
                "configuration.anniversaryNotices",
                Feedback.ANNIVERSARIES::get,
                value -> {
                    Feedback.ANNIVERSARIES.set(value);
                    Feedback.ANNIVERSARIES.save();
                });
        screen.number(
                "noticeDuration",
                () -> (int) Math.round(Feedback.DURATION.get() * 100),
                value -> {
                    Feedback.DURATION.set(value / 100.);
                    Feedback.DURATION.save();
                },
                50,
                300,
                25,
                "%");
        screen.toggle(
                "configuration.partnerCarriedOnly",
                Feedback.CARRIED::get,
                value -> {
                    Feedback.CARRIED.set(value);
                    Feedback.CARRIED.save();
                });
        screen.toggle(
                "configuration.partnerSentOnly",
                Feedback.SENT::get,
                value -> {
                    Feedback.SENT.set(value);
                    Feedback.SENT.save();
                });
        screen.toggle(
                "configuration.musicParticles",
                Feedback.MUSIC::get,
                value -> {
                    Feedback.MUSIC.set(value);
                    Feedback.MUSIC.save();
                });
        screen.number(
                "musicParticleLimit",
                Feedback.LIMIT::get,
                value -> {
                    Feedback.LIMIT.set(value);
                    Feedback.LIMIT.save();
                },
                1,
                48,
                1,
                "");
        screen.number(
                "musicParticleDistance",
                Feedback.DISTANCE::get,
                value -> {
                    Feedback.DISTANCE.set(value);
                    Feedback.DISTANCE.save();
                },
                4,
                64,
                4,
                "");
        screen.toggle(
                "configuration.rescueParticles",
                Feedback.RESCUE::get,
                value -> {
                    Feedback.RESCUE.set(value);
                    Feedback.RESCUE.save();
                });
        screen.number(
                "rescueParticleCount",
                Feedback.RESCUE_COUNT::get,
                value -> {
                    Feedback.RESCUE_COUNT.set(value);
                    Feedback.RESCUE_COUNT.save();
                },
                2,
                48,
                2,
                "");
        screen.number(
                "particleSize",
                () -> (int) Math.round(Feedback.SIZE.get() * 100),
                value -> {
                    Feedback.SIZE.set(value / 100.);
                    Feedback.SIZE.save();
                },
                50,
                200,
                10,
                "%");
        screen.toggle(
                "configuration.voiceEvents",
                Feedback.EVENTS::get,
                value -> {
                    Feedback.EVENTS.set(value);
                    Feedback.EVENTS.save();
                });
        screen.number(
                "voiceVolume",
                () -> (int) Math.round(Feedback.VOLUME.get() * 100),
                value -> {
                    Feedback.VOLUME.set(value / 100.);
                    Feedback.VOLUME.save();
                },
                0,
                100,
                10,
                "%");
        screen.cycle(
                "partnerSerialDisplay",
                "configuration.serialDisplay.",
                Feedback.SERIAL_DISPLAY::get,
                v -> {
                    Feedback.SERIAL_DISPLAY.set(v);
                    Feedback.SERIAL_DISPLAY.save();
                });
        screen.cycle(
                "partnerSort",
                "album.order.",
                Feedback.SORT::get,
                v -> {
                    Feedback.SORT.set(v);
                    Feedback.SORT.save();
                });
        screen.cycle(
                "voiceRate",
                "configuration.voiceRate.",
                Feedback.RATE::get,
                v -> {
                    Feedback.RATE.set(v);
                    Feedback.RATE.save();
                });
        screen.toggle(
                "configuration.voiceCaptions",
                Feedback.CAPTIONS::get,
                v -> {
                    Feedback.CAPTIONS.set(v);
                    Feedback.CAPTIONS.save();
                });
        screen.toggle(
                "configuration.voices",
                Feedback.VOICES::get,
                v -> {
                    Feedback.VOICES.set(v);
                    Feedback.VOICES.save();
                });
        screen.add(
                () -> Component.translatable(Bapp.ID + ".configuration.title"),
                () -> {
                    var mod =
                            net.neoforged.fml.ModList.get()
                                    .getModContainerById(Bapp.ID)
                                    .orElseThrow();
                    net.minecraft.client.Minecraft.getInstance()
                            .setScreen(
                                    new net.neoforged.neoforge.client.gui.ConfigurationScreen(
                                            mod, screen));
                });
    }
}
