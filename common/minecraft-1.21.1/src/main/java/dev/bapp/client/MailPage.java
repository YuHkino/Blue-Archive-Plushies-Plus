package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.*;
import dev.bapp.TabletRequests.*;
import dev.bapp.TabletView.Reply;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class MailPage {
    private static final int STEP = 200 / TabletPlatform.COLORS;

    static int ribbon(int index) {
        return TabletPlatform.COLORS == 4
                ? RIBBON[index & 3]
                : 0xff000000 | DyeColor.byId(index & 15).getTextureDiffuseColor();
    }

    private record Tab(int x, int width, String label, String action) {
        boolean hit(TabletScreen ui) {
            return ui.hit(x, 5, width, 17);
        }
    }

    private static final List<Tab> TABS =
            TabletPlatform.ARCHIVE
                    ? List.of(
                            new Tab(8, 82, "office", "mail"), new Tab(94, 68, "letters", "letters"),
                            new Tab(166, 65, "sentMail", "sentLetters"),
                                    new Tab(235, 80, "compose", "compose"))
                    : List.of(
                            new Tab(111, 100, "office", "mail"),
                            new Tab(216, 98, "compose", "compose"));
    private static final int CTA_X = 130, CTA_Y = 168, CTA_W = 112;
    private String folder = "mail";
    private final TabletScreen ui;

    MailPage(TabletScreen ui) {
        this.ui = ui;
    }

    void deskPage(GuiGraphics g, float partial) {
        var rows = ui.progress.desk();
        renderDeskFrame(g, rows);
        if (!ui.composing && (rows.isEmpty() || loading())) {
            g.fill(8, 34, 364, 222, 0xfff7fcff);
            g.fill(8, 34, 364, 37, 0xff55d9e9);
            ui.officeIcon(g, 158, 49, 56);
            if (loading()) {
                ui.label(g, tr("loadingMail"), 18, 120, 336, BLUE);
                return;
            }
            boolean inbox = folder.equals("mail");
            ui.label(g, tr(inbox ? "emptyOffice" : "emptyHistory"), 18, 114, 336, INK);
            ui.paragraph(
                    g, tr(inbox ? "emptyOfficeHint" : "emptyHistoryHint"), 32, 131, 308, 30, true);
            ui.cardButton(g, CTA_X, CTA_Y, CTA_W, tr(inbox ? "compose" : "office"), true);
            return;
        }
        g.fill(8, 34, 137, 222, WHITE);
        g.fill(143, 34, 364, 222, WHITE);
        if (ui.composing) {
            renderComposer(g, partial);
            return;
        }
        var r = rows.get(ui.rowIndex);
        renderRecord(g, r);
    }

    private static final int REPLY_DISPLAY_MILLIS = 5000;

    private void renderDeskFrame(GuiGraphics g, List<CompoundTag> rows) {
        g.fill(0, 0, W, H, INK);
        g.fill(0, 26, W, 230, 0xffe2f3fc);
        if (!TabletPlatform.ARCHIVE) {
            ui.label(g, literal("S C H A L E   /   03"), 8, 9, 98, WHITE);
        }
        for (var tab : TABS) {
            ui.cardButton(
                    g,
                    tab.x,
                    5,
                    tab.width,
                    tr(tab.label),
                    tab.action.equals(ui.composing ? "compose" : folder));
        }
        ui.cardButton(g, 319, 5, 45, tr("refresh"), false);
        ui.cardButton(g, 9, 235, 98, tr("back"), false);
        boolean recent = Util.getMillis() - ui.opened < REPLY_DISPLAY_MILLIS;
        if (recent && (ui.progress.reply() == Reply.FAILED || ui.progress.reply() == Reply.DONE)) {
            boolean failed = ui.progress.reply() == Reply.FAILED;
            ui.label(
                    g,
                    tr(failed ? "failed" : "done"),
                    113,
                    239,
                    251,
                    failed ? 0xffffb497 : 0xff75f4db);
        } else {
            boolean warning =
                    !ui.composing
                            && !rows.isEmpty()
                            && switch (rows.get(ui.rowIndex).getString("state")) {
                                case "unknown", "transit", "conflict" -> true;
                                default -> false;
                            };
            ui.label(
                    g,
                    tr(ui.composing ? "wrapHint" : warning ? "deskHint" : "mailHint"),
                    113,
                    239,
                    251,
                    WHITE);
        }
    }

    private void renderComposer(GuiGraphics g, float partial) {
        var plush = Minecraft.getInstance().player.getOffhandItem();
        if (TabletAccess.plush(plush)) {
            String id =
                    net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(plush.getItem())
                            .getPath();
            ui.doll(g, id, 72, 105, 88, 0);
            ui.label(g, plush.getHoverName(), 12, 161, 121, INK);
        } else {
            ui.paragraph(g, tr("prepare"), 18, 79, 109, 80);
        }
        g.fill(16, 190, 129, 196, ribbon(ui.color));
        ui.label(g, tr("recipient"), 152, 45, 202, BLUE);
        ui.target.render(g, ui.mx, ui.my, partial);
        ui.label(g, tr("message"), 152, 85, 202, BLUE);
        ui.note.render(g, ui.mx, ui.my, partial);
        for (int i = 0; i < TabletPlatform.COLORS; i++) {
            int x = 156 + STEP * i;
            g.fill(x, 131, x + STEP - 2, 148, i == ui.color ? INK : 0xffe3f2fb);
            g.fill(x + 2, 133, x + STEP - 4, 146, ribbon(i));
        }
        ui.label(g, tr("boxCost"), 151, 158, 205, INK);
        if (TabletAccess.standard(plush)) {
            ui.label(
                    g, Component.translatable(Bapp.ID + ".sew.registerFirst"), 151, 192, 205, BLUE);
        } else {
            ui.cardButton(
                    g,
                    161,
                    188,
                    184,
                    ui.confirm ? tr("confirm", ui.target.getValue()) : tr("send"),
                    true);
        }
    }

    private void renderRecord(GuiGraphics g, CompoundTag record) {
        var state = record.getString("state");
        String role = record.getString("role");
        if (TabletAccess.roles().contains(role)) {
            ui.doll(g, role, 72, 99, 83, 0);
            ui.label(g, ui.name(role), 13, 150, 119, INK);
        } else {
            ui.officeIcon(g, 40, 66, 64);
            ui.label(g, tr(state.equals("letters") ? "letters" : "office"), 13, 150, 119, INK);
        }
        ui.cardButton(g, 14, 192, 25, literal("<"), false);
        ui.cardButton(g, 105, 192, 25, literal(">"), false);
        ui.label(
                g,
                literal(
                        (ui.progress.cursor().mail() / TabletPlatform.MAIL * TabletPlatform.MAIL
                                        + ui.rowIndex
                                        + 1)
                                + " / "
                                + ui.progress.cursor().messages()),
                40,
                196,
                64,
                INK);
        g.fill(151, 41, 356, 62, 0xffe0f2fc);
        g.fill(
                151,
                41,
                156,
                62,
                record.contains("color") ? ribbon(record.getInt("color")) : 0xff55d9e9);
        ui.label(g, tr(state.equals("letters") ? "letters" : "status." + state), 154, 47, 199, INK);
        if (record.contains("day")) {
            ui.label(g, tr("day", record.getLong("day")), 151, 72, 205, BLUE);
        }
        if (record.contains("serialLabel") && TabletPlatform.display() != Display.HIDDEN) {
            ui.label(
                    g,
                    literal(
                            record.getString(
                                    TabletPlatform.display() == Display.FULL
                                            ? "serialLabel"
                                            : "shortId")),
                    151,
                    177,
                    205,
                    BLUE);
        }
        if (record.contains("fromName")) {
            ui.label(
                    g,
                    literal(record.getString("fromName") + "  >  " + record.getString("toName")),
                    152,
                    92,
                    203,
                    INK);
            ui.paragraph(g, literal(record.getString("note")), 155, 111, 196, 65);
        } else {
            ui.label(g, literal(record.getString("world")), 151, 93, 205, INK);
            ui.label(g, literal(record.getString("pos")), 151, 109, 205, INK);
            ui.label(g, literal(record.getString("id")), 151, 133, 205, BLUE);
            ui.cardButton(g, 157, 154, 193, tr("copyId"), false);
        }
        if (state.equals("death")) {
            ui.label(g, tr("deathHint"), 148, 192, 211, BLUE);
        }
        if (state.equals("unknown") || state.equals("transit") || state.equals("conflict")) {
            ui.label(g, tr("recoveryWarning"), 148, 192, 211, 0xffae3155);
        }
        if (record.contains("ticket")) {
            boolean inbox = state.equals("inbox");
            String label = state.equals("gift") ? "withdraw" : "claim";
            ui.cardButton(g, 157, 190, inbox ? 93 : 193, tr(label), true);
            if (inbox) {
                ui.cardButton(g, 255, 190, 95, tr("decline"), false);
            }
        }
    }

    private static int sequence;
    private Mail pending;
    private long started;

    void checkTimeout() {
        if (pending == null || Util.getMillis() - started < 10_000) {
            return;
        }
        pending = null;
        var player = Minecraft.getInstance().player;
        ui.onClose();
        if (player != null) {
            player.displayClientMessage(tr("checkResult"), false);
        }
    }

    private void submit(String action, String ticket, String target, String note, int color) {
        if (pending != null && !loading()) {
            return;
        }
        started = Util.getMillis();
        if (++sequence == 0) {
            ++sequence;
        }
        pending = new Mail(action, ticket, target, note, color, sequence);
        TabletPlatform.mail(pending);
    }

    boolean accepts(TabletView data) {
        if (pending == null || pending.request() != data.cursor().request()) {
            return false;
        }
        var sent = pending;
        pending = null;
        if (data.reply() == Reply.BUSY) {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                player.displayClientMessage(tr("failed"), true);
            }
            return false;
        }
        if (!sent.expects(data.reply(), data.cursor().request())) {
            return false;
        }
        if (sent.action().equals("send")) {
            return ui.composing
                    && sent.target().equals(ui.target.getValue().strip())
                    && sent.message().equals(ui.note.getValue())
                    && sent.color() == ui.color;
        }
        if (sent.action().equals("refresh")) {
            return true;
        }
        if (ui.composing) {
            return false;
        }
        if (data.reply() == Reply.MAIL) {
            folder = sent.action();
            return true;
        }
        var rows = ui.progress.desk();
        return ui.rowIndex < rows.size()
                && sent.ticket().equals(rows.get(ui.rowIndex).getString("ticket"));
    }

    void restore(MailPage old) {
        folder = old.folder;
    }

    private boolean loading() {
        return pending != null
                && switch (pending.action()) {
                    case "mail", "letters", "sentLetters", "refresh" -> true;
                    default -> false;
                };
    }

    void cancel() {
        pending = null;
        folder = "mail";
    }

    private void compose() {
        cancel();
        ui.composing = true;
    }

    void enter() {
        submit("mail", "", "", "", 0);
    }

    void deskTurn(int step) {
        var cursor = ui.progress.cursor();
        if (pending != null
                || ui.composing
                || ui.progress.desk().isEmpty()
                || cursor.messages() == 0) {
            return;
        }
        int next =
                Math.floorMod(
                        cursor.mail() / TabletPlatform.MAIL * TabletPlatform.MAIL
                                + ui.rowIndex
                                + step,
                        cursor.messages());
        if (next / TabletPlatform.MAIL == cursor.mail() / TabletPlatform.MAIL) {
            pending = null;
            ui.rowIndex = next % TabletPlatform.MAIL;
        } else {
            submit("mail", "", "", "", next);
        }
    }

    boolean deskClick(int button) {
        ui.target.setFocused(false);
        ui.note.setFocused(false);
        boolean ready = ui.confirm;
        ui.confirm = false;
        if (pending != null && !loading()) {
            return true;
        }
        if (button == 0) {
            if (ui.hit(9, 235, 98, 17)) {
                cancel();
                ui.desk = false;
                ui.composing = false;
                return true;
            }
            for (var tab : TABS) {
                if (tab.hit(ui)) {
                    if (tab.action.equals("compose")) {
                        compose();
                    } else {
                        ui.composing = false;
                        submit(tab.action, "", "", "", 0);
                    }
                    return true;
                }
            }
            if (ui.hit(319, 5, 45, 17)) {
                submit(ui.composing || folder.equals("mail") ? "refresh" : folder, "", "", "", 0);
                return true;
            }
        }
        if (!ui.composing && (loading() || ui.progress.desk().isEmpty())) {
            if (button == 0 && !loading() && ui.hit(CTA_X, CTA_Y, CTA_W, 17)) {
                if (folder.equals("mail")) {
                    compose();
                } else {
                    enter();
                }
            }
            return true;
        }
        if (ui.composing) {
            for (var field : List.of(ui.target, ui.note)) {
                if (field.isMouseOver(ui.mx, ui.my)) {
                    field.setFocused(true);
                    field.mouseClicked(ui.mx, ui.my, button);
                    return true;
                }
            }
            for (int i = 0; i < TabletPlatform.COLORS; i++) {
                if (ui.hit(156 + STEP * i, 131, STEP - 2, 17)) {
                    ui.color = i;
                }
            }
            if (button == 0
                    && ui.hit(161, 188, 184, 17)
                    && ui.progress.offhand().length() == 36
                    && !ui.target.getValue().isBlank()) {
                if (!ready) {
                    ui.confirm = true;
                } else {
                    submit(
                            "send",
                            ui.progress.offhand(),
                            ui.target.getValue().strip(),
                            ui.note.getValue(),
                            ui.color);
                }
            }
        } else if (!ui.progress.desk().isEmpty() && button == 0) {
            var r = ui.progress.desk().get(ui.rowIndex);
            if (ui.hit(14, 192, 25, 17)) {
                deskTurn(-1);
            } else if (ui.hit(105, 192, 25, 17)) {
                deskTurn(1);
            } else if (!r.contains("fromName") && ui.hit(157, 154, 193, 17)) {
                Minecraft.getInstance().keyboardHandler.setClipboard(r.getString("id"));
            } else if (r.contains("ticket")) {
                boolean incoming = r.getString("state").equals("inbox");
                if (ui.hit(157, 190, incoming ? 93 : 193, 17)) {
                    String ticket = r.getString("ticket");
                    submit("claim", ticket, "", "", 0);
                } else if (incoming && ui.hit(255, 190, 95, 17)) {
                    submit("decline", r.getString("ticket"), "", "", 0);
                }
            }
        }
        return true;
    }
}
