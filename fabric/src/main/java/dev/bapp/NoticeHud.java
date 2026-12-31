package dev.bapp;

import java.util.ArrayDeque;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

final class NoticeHud {
    private record Notice(Component title, Component detail, boolean card, long duration) {}

    private static final ArrayDeque<Notice> queue = new ArrayDeque<>();
    private static long started;

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(
                BondNotice.TYPE,
                (notice, ctx) -> {
                    var prefs = FabricClient.PREFERENCES;
                    boolean card = notice.anniversary();
                    if (queue.size() >= 16 || !(card ? prefs.anniversary : prefs.bond)) {
                        return;
                    }
                    var item = Bapp.PLUSHIES.get(notice.role());
                    if (item == null) {
                        return;
                    }
                    var title =
                            card
                                    ? PartnerCommands.text("notice.anniversary")
                                    : PartnerCommands.text("notice.bond", notice.value());
                    var detail = item.getDescription().copy();
                    if (card) {
                        detail.append("  ")
                                .append(PartnerCommands.text("album.anniversary", notice.value()));
                    }
                    queue.addLast(
                            new Notice(title, detail, card, (card ? 65L : 42L) * prefs.duration));
                });
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> {
                    queue.clear();
                    started = 0;
                });
        HudRenderCallback.EVENT.register((g, delta) -> render(g));
    }

    private static void render(GuiGraphics g) {
        if (queue.isEmpty()) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        var active = queue.getFirst();
        long now = Util.getMillis();
        if (started == 0) {
            started = now;
        }
        if (now - started >= active.duration()) {
            queue.removeFirst();
            started = 0;
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        int boxWidth = active.card() ? 292 : 274;
        int x = width - boxWidth - 12;
        int y = 32;
        int height = active.card() ? 43 : 31;
        g.fill(x + 2, y + 3, x + boxWidth + 2, y + height + 3, 0x50304760);
        g.fill(x, y, x + boxWidth, y + height, active.card() ? 0xffeaf8ff : 0xfff5fbff);
        g.fill(x, y, x + 4, y + height, active.card() ? 0xffffcf66 : 0xff28b9c3);
        g.fill(x + 4, y, x + boxWidth, y + 1, 0xff9bdce7);
        g.drawString(
                mc.font,
                Language.getInstance()
                        .getVisualOrder(mc.font.substrByWidth(active.title(), boxWidth - 20)),
                x + 12,
                y + 5,
                0xff173958,
                false);
        g.drawString(
                mc.font,
                Language.getInstance()
                        .getVisualOrder(mc.font.substrByWidth(active.detail(), boxWidth - 20)),
                x + 12,
                y + (active.card() ? 23 : 18),
                0xff39718c,
                false);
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
