package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.TabletRequests.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/** Bind the shared tablet to NeoForge packets and client preferences. */
final class TabletPlatform {
    static final boolean ARCHIVE = false, ADOPT_NUMBERED = true;
    static final int COLORS = 4;

    static List<Component> statistics(CompoundTag row) {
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

    static Holder<MobEffect> effect(String id) {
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

    public static void addPlatformSettings(TabletSettingsScreen screen) {
        screen.add(
                () -> Component.translatable(Bapp.ID + ".configuration.title"),
                () -> {
                    var mod = ModList.get().getModContainerById(Bapp.ID).orElseThrow();
                    Minecraft.getInstance().setScreen(new ConfigurationScreen(mod, screen));
                });
    }
}
