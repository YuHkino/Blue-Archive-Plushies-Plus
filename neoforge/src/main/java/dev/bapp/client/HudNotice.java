package dev.bapp.client;

import dev.bapp.Bapp;
import dev.bapp.CompanionNotice;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Short-lived player-facing notifications, kept independent of the tablet screens. */
final class HudNotice {
    private record Notice(Component title, Component detail, boolean card, long duration) {}

    private static final ArrayDeque<Notice> QUEUED = new ArrayDeque<>();
    private static final Set<String> ANNOUNCED = new LinkedHashSet<>();
    private static final Map<String, CompanionNotice> PENDING_BOND = new LinkedHashMap<>();
    private static Notice active;
    private static long started;
    private static long session;

    private HudNotice() {}

    static void clear() {
        active = null;
        QUEUED.clear();
        ANNOUNCED.clear();
        PENDING_BOND.clear();
        session++;
    }

    static void receive(CompanionNotice notice) {
        long receivedSession = session;
        Minecraft.getInstance()
                .execute(
                        () -> {
                            if (receivedSession != session || !Feedback.BOND_NOTICES.get()) {
                                return;
                            }
                            // Coalesce a burst for one design while keeping other designs in
                            // arrival order.
                            PENDING_BOND.merge(
                                    notice.role(),
                                    notice,
                                    (old, next) -> old.level() > next.level() ? old : next);
                            flushPending();
                        });
    }

    private static void flushPending() {
        while (!PENDING_BOND.isEmpty() && (active == null || QUEUED.size() < 4)) {
            var first = PENDING_BOND.entrySet().iterator();
            var notice = first.next().getValue();
            first.remove();
            enqueue(
                    new Notice(
                            Component.translatable(Bapp.ID + ".notice.bond", notice.level()),
                            displayName(notice.role()),
                            false,
                            Math.round(4200 * Feedback.DURATION.get())));
        }
    }

    static void anniversary(String role, String serial, int day) {
        if (!Feedback.ANNIVERSARIES.get()) {
            return;
        }
        String key = serial + ":" + day;
        if (ANNOUNCED.contains(key) || (active != null && QUEUED.size() >= 4)) {
            return;
        }
        ANNOUNCED.add(key);
        if (ANNOUNCED.size() > 256) {
            ANNOUNCED.remove(ANNOUNCED.iterator().next());
        }
        enqueue(
                new Notice(
                        Component.translatable(Bapp.ID + ".notice.anniversary"),
                        displayName(role)
                                .copy()
                                .append("  ")
                                .append(
                                        Component.translatable(
                                                Bapp.ID + ".album.anniversary", day)),
                        true,
                        Math.round(6500 * Feedback.DURATION.get())));
    }

    private static Component displayName(String role) {
        var item = Bapp.PLUSHIES.get(role);
        return item == null ? Component.literal(role) : item.get().getDescription();
    }

    private static void enqueue(Notice notice) {
        if (active == null) {
            active = notice;
            started = net.minecraft.Util.getMillis();
        } else if (QUEUED.size() < 4) {
            QUEUED.addLast(notice);
        }
    }

    static void render(RenderGuiEvent.Post event) {
        flushPending();
        if (active == null) {
            return;
        }
        long now = net.minecraft.Util.getMillis();
        if (now - started >= active.duration()) {
            active = QUEUED.pollFirst();
            started = now;
            flushPending();
            if (active == null) {
                return;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int width = mc.getWindow().getGuiScaledWidth();
        int boxWidth = active.card() ? 292 : 274;
        int x = width - boxWidth - 12;
        int y = 32;
        int height = active.card() ? 43 : 31;
        g.fill(x + 2, y + 3, x + boxWidth + 2, y + height + 3, 0x50304760);
        g.fill(x, y, x + boxWidth, y + height, active.card() ? 0xffeaf8ff : 0xfff5fbff);
        g.fill(x, y, x + 4, y + height, active.card() ? 0xffffcf66 : 0xff28b9c3);
        g.fill(x + 4, y, x + boxWidth, y + 1, 0xff9bdce7);
        g.drawString(mc.font, active.title(), x + 12, y + 5, 0xff173958, false);
        g.drawString(
                mc.font, active.detail(), x + 12, y + (active.card() ? 23 : 18), 0xff39718c, false);
        int progress =
                (int)
                        ((boxWidth - 8)
                                * Math.max(0, 1 - (now - started) / (double) active.duration()));
        g.fill(
                x + 4,
                y + height - 2,
                x + 4 + progress,
                y + height - 1,
                active.card() ? 0xffffbd4c : 0xff39c6cb);
    }
}
