package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.*;
import dev.bapp.TabletRequests.*;
import dev.bapp.core.Bond;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

/** Compact list-and-profile view. Filtering and ordering are evaluated before server pagination. */
public final class PartnerPage {
    private static final int ROW_Y = 56, ROW_H = 24, ROWS = 7;

    private record Button(int x, int y, int width) {
        boolean hit(TabletScreen ui) {
            return ui.hit(x, y, width, 17);
        }

        void draw(TabletScreen ui, GuiGraphics g, Component text, boolean active) {
            ui.cardButton(g, x, y, width, text, active);
        }
    }

    private static final Button PROFILE = new Button(164, 5, 63),
            HISTORY = new Button(232, 5, 63),
            GIFTS = new Button(300, 5, 63),
            SEARCH = new Button(124, 32, 34),
            ORDER = new Button(164, 32, 63),
            CARRIED = new Button(232, 32, 63),
            SENT = new Button(300, 32, 63),
            STAR = new Button(337, 60, 20),
            LOCATE = new Button(235, 101, 58),
            COPY = new Button(297, 101, 60),
            ERASE = new Button(170, 201, 91),
            RETIRE = new Button(266, 201, 91),
            PREV = new Button(9, 235, 28),
            NEXT = new Button(130, 235, 28),
            BACK = new Button(164, 235, 78),
            ADOPT = new Button(247, 235, 116);
    private final TabletScreen ui;

    PartnerPage(TabletScreen ui) {
        this.ui = ui;
    }

    private static int sequence;
    private static int operation;
    private Waiting waiting;

    private void submit(String action, String serial, String ticket) {
        if (++operation == 0) {
            ++operation;
        }
        var packet = new Management(action, serial, ticket, operation);
        waiting = new Waiting(packet, net.minecraft.Util.getMillis());
        TabletPlatform.manage(packet);
    }

    void checkTimeout() {
        if (waiting != null && waiting.expired(net.minecraft.Util.getMillis())) {
            var player = Minecraft.getInstance().player;
            if (waiting.sent().action().equals("prepare") && player != null) {
                player.displayClientMessage(tr("deleteFailed"), true);
            }
            leavePending();
        }
    }

    boolean leavePending() {
        if (waiting == null) {
            return false;
        }
        boolean prepare = waiting.sent().action().equals("prepare");
        waiting = null;
        ui.deleteMode = ui.adoptionMode = 0;
        ui.deleteTicket = "";
        ui.partnerSearch.setFocused(false);
        if (!prepare) {
            ui.onClose();
            var player = Minecraft.getInstance().player;
            if (player != null) {
                player.displayClientMessage(tr("checkResult"), false);
            }
        }
        return true;
    }

    private int pending;
    private Order order = TabletPlatform.order();
    private boolean carried = TabletPlatform.carried(), sent = TabletPlatform.sent();
    private String submitted = "";

    void enter() {
        request(0);
    }

    private List<Integer> roleHints(String text) {
        String q = text.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return List.of();
        }
        var matches = new ArrayList<Integer>();
        int index = 0;
        for (String id : TabletAccess.searchRoles()) {
            if (id.contains(q) || ui.name(id).getString().toLowerCase(Locale.ROOT).contains(q)) {
                matches.add(index);
            }
            if (matches.size() == TabletAccess.limit()) {
                break;
            }
            index++;
        }
        return matches;
    }

    void request(int page) {
        if (page == 0) {
            submitted = ui.partnerSearch.getValue();
        }
        pending = ++sequence;
        TabletPlatform.query(
                new Query(
                        submitted,
                        roleHints(submitted),
                        order.ordinal(),
                        carried,
                        sent,
                        page,
                        pending));
    }

    boolean accepts(int request) {
        return pending != 0 && pending == request;
    }

    void restore(PartnerPage previous) {
        order = previous.order;
        carried = previous.carried;
        sent = previous.sent;
        submitted = previous.submitted;
    }

    private void milestone(net.minecraft.nbt.CompoundTag r) {
        int[] days = r.getIntArray("anniversaries");
        if (days.length > 0) {
            TabletPlatform.anniversary(
                    r.getString("role"), r.getString("fullSerial"), days[days.length - 1]);
        }
    }

    private int visibleStart(int size) {
        int start = ui.partnerListStart;
        if (ui.partnerIndex < start) {
            start = ui.partnerIndex;
        }
        if (ui.partnerIndex >= start + ROWS) {
            start = ui.partnerIndex - ROWS + 1;
        }
        start = Math.clamp(start, 0, Math.max(0, size - ROWS));
        ui.partnerListStart = start;
        return start;
    }

    private static String twoDigits(long n) {
        return n < 10 ? "0" + n : Long.toString(n);
    }

    private String metric(net.minecraft.nbt.CompoundTag tag, String key) {
        long v = tag.getLong(key);
        return switch (key) {
            case "time" -> v / 3600 + ":" + twoDigits(v / 60 % 60) + ":" + twoDigits(v % 60);
            case "meters" -> v + " m";
            default -> Long.toString(v);
        };
    }

    private void list(GuiGraphics g, List<net.minecraft.nbt.CompoundTag> rows) {
        g.fill(9, 55, 158, 224, WHITE);
        int start = visibleStart(rows.size());
        for (int visible = 0; visible < ROWS && start + visible < rows.size(); visible++) {
            int index = start + visible, y = ROW_Y + visible * ROW_H;
            var row = rows.get(index);
            Component name =
                    row.contains("name")
                            ? literal(row.getString("name"))
                            : ui.name(row.getString("role"));
            boolean active = index == ui.partnerIndex;
            g.fill(
                    9,
                    y,
                    155,
                    y + 23,
                    active ? 0xffc4f5f8 : ui.hit(9, y, 146, 23) ? 0xffeaf6fc : WHITE);
            if (active) {
                g.fill(9, y, 12, y + 23, 0xff18b7c9);
            }
            if (row.getBoolean("carried")) {
                g.fill(16, y + 10, 20, y + 14, 0xff13b7a6);
            }
            ui.label(g, name, 24, y + 7, 81, INK, 0);
            if (row.getBoolean("starred")) {
                ui.label(g, literal("★"), 107, y + 7, 11, 0xffea9a13);
            }
            g.fill(121, y + 5, 151, y + 18, active ? WHITE : 0xffeaf6fc);
            ui.label(g, literal("Lv." + Bond.level(row.getInt("bond"))), 122, y + 7, 28, BLUE);
            if (visible < ROWS - 1) {
                g.fill(16, y + 23, 151, y + 24, 0xffe5f3fc);
            }
        }
        if (rows.size() > ROWS) {
            g.fill(155, ROW_Y, 158, ROW_Y + ROWS * ROW_H, 0xffd3e7f4);
            int thumb = Math.max(16, ROWS * ROW_H * ROWS / rows.size());
            int travel = ROWS * ROW_H - thumb;
            int top = ROW_Y + travel * start / (rows.size() - ROWS);
            g.fill(155, top, 158, top + thumb, 0xff4ca6c1);
        }
    }

    private void field(GuiGraphics g, int y, String key, String value) {
        ui.label(g, tr(key), 172, y, 79, BLUE, 0);
        ui.label(g, literal(value), 254, y, 101, INK, 1);
    }

    private void profile(GuiGraphics g, net.minecraft.nbt.CompoundTag r) {
        var total = r.getCompound("total");
        String role = r.getString("role");
        Component name = r.contains("name") ? literal(r.getString("name")) : ui.name(role);
        g.fill(170, 61, 229, 118, 0xffeaf6fc);
        if (ui.adoptionMode == 0 && ui.deleteMode == 0) {
            ui.clippedDoll(g, role, 170, 61, 229, 118, 52);
        }
        ui.label(g, name, 235, 64, 98, INK, 0);
        boolean starred = r.getBoolean("starred");
        if (!r.getBoolean("away")) {
            g.fill(337, 60, 357, 77, starred ? 0xffffedbe : STAR.hit(ui) ? 0xffcbf4ff : 0xffeaf6fc);
        }
        if (!r.getBoolean("away")) {
            ui.label(g, literal(starred ? "★" : "☆"), 337, 64, 20, starred ? 0xffb87400 : BLUE);
        }

        int bond = r.getInt("bond"), level = Bond.level(bond), next = Bond.next(bond);
        ui.label(g, tr("bond").copy().append(" Lv." + level), 235, 80, 59, BLUE, 0);
        ui.label(g, literal(bond / Bond.UNIT + " / " + next), 297, 80, 60, INK, 1);
        g.fill(235, 92, 357, 96, 0xffd9edff);
        g.fill(235, 92, 235 + 122 * bond / (Bond.UNIT * next), 96, 0xff18c5ca);
        if (r.getBoolean("managed")) {
            LOCATE.draw(ui, g, tr("locate"), true);
        } else {
            ui.label(g, tr("historyOnly"), LOCATE.x, LOCATE.y + 4, LOCATE.width, BLUE);
        }
        COPY.draw(ui, g, tr("copySerial"), false);

        var display = TabletPlatform.display();
        if (display != Display.HIDDEN) {
            g.fill(170, 123, 357, 138, 0xffedf6ff);
            ui.label(
                    g,
                    literal(
                            display == Display.FULL
                                    ? r.getString("fullSerial")
                                    : "#" + r.getString("shortId")),
                    172,
                    126,
                    183,
                    BLUE);
        }
        field(g, 142, "maker", total.contains("maker") ? total.getString("maker") : "—");
        field(g, 156, "date", total.contains("date") ? total.getString("date") : "—");
        field(g, 170, "time", metric(r, "time"));
        int[] anniversaries = r.getIntArray("anniversaries");
        if (anniversaries.length > 0) {
            ui.label(
                    g,
                    tr("anniversary", anniversaries[anniversaries.length - 1]),
                    172,
                    184,
                    183,
                    BLUE);
        } else if (total.contains("dimensions")) {
            field(g, 184, "worlds", Integer.toString(total.getInt("dimensions")));
        } else {
            field(g, 184, "total", metric(r, "meters"));
        }

        g.fill(170, 197, 357, 198, 0xffdceaf4);
        if (!r.getBoolean("away")) {
            management(g, ERASE, "eraseRecord", 0xffedf3f9, BLUE);
        }
        if (r.getBoolean("canRetire")) {
            management(g, RETIRE, "retire", 0xffffedf2, 0xffae3155);
        }
    }

    private void management(GuiGraphics g, Button button, String key, int background, int ink) {
        boolean hover = button.hit(ui);
        g.fill(
                button.x,
                button.y,
                button.x + button.width,
                button.y + 17,
                hover ? ink : background);
        ui.label(g, tr(key), button.x + 3, button.y + 4, button.width - 6, hover ? WHITE : ink);
    }

    private void history(GuiGraphics g, net.minecraft.nbt.CompoundTag r) {
        var mem = r.getCompound("memories");
        var keys =
                mem.getAllKeys().stream()
                        .sorted(
                                Comparator.comparingLong(mem::getLong)
                                        .reversed()
                                        .thenComparing(Comparator.naturalOrder()))
                        .toList();
        int normalPages = Math.max(1, (keys.size() + 7) / 8);
        int pages = normalPages + (r.getBoolean("history") ? 1 : 0);
        ui.memoryPage = Math.floorMod(ui.memoryPage, pages);
        if (ui.memoryPage == normalPages) {
            var entries = TabletPlatform.statistics(r);
            for (int i = 0; i < entries.size(); i++) {
                ui.label(g, entries.get(i), 168, 61 + 15 * i, 191, INK);
            }
        }
        for (int i = 0; i < 8 && ui.memoryPage * 8 + i < keys.size(); i++) {
            String key = keys.get(ui.memoryPage * 8 + i);
            int y = 57 + i * 18;
            boolean hover = ui.hit(168, y, 191, 16);
            g.fill(168, y, 359, y + 16, hover ? 0xffb1f5f6 : 0xffedf6ff);
            ui.label(g, tr("day", mem.getLong(key)), 170, y + 3, 66, BLUE);
            ui.label(g, Component.translatable(Bapp.ID + ".memory." + key), 238, y + 3, 117, INK);
            if (hover) {
                ui.tip = Component.translatable(Bapp.ID + ".memory." + key + ".desc");
            }
        }
        ui.cardButton(g, 168, 204, 26, literal("‹"), false);
        ui.label(g, literal((ui.memoryPage + 1) + " / " + pages), 201, 208, 120, INK);
        ui.cardButton(g, 329, 204, 26, literal("›"), false);
    }

    private void gifts(GuiGraphics g, net.minecraft.nbt.CompoundTag r) {
        var letters = r.getCompound("total").getList("gifts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (letters.isEmpty()) {
            ui.label(g, tr("noMail"), 168, 118, 190, BLUE);
            return;
        }
        ui.memoryPage = Math.floorMod(ui.memoryPage, letters.size());
        var letter = letters.getCompound(ui.memoryPage);
        g.fill(172, 62, 354, 67, MailPage.ribbon(letter.getInt("color")));
        ui.label(
                g,
                literal(letter.getString("fromName") + " > " + letter.getString("toName")),
                173,
                77,
                180,
                INK);
        if (letter.contains("day")) {
            ui.label(g, tr("day", letter.getLong("day")), 173, 98, 180, BLUE);
        }
        ui.paragraph(g, literal(letter.getString("note")), 178, 119, 166, 65);
        ui.cardButton(g, 168, 204, 26, literal("‹"), false);
        ui.label(g, literal((ui.memoryPage + 1) + " / " + letters.size()), 201, 208, 120, INK);
        ui.cardButton(g, 329, 204, 26, literal("›"), false);
    }

    void companionPage(GuiGraphics g, float partial) {
        var rows = ui.progress.companions();
        g.fill(0, 0, W, H, INK);
        g.fill(0, 26, W, 230, 0xffe5f3fc);
        ui.label(g, tr("partners"), 14, 9, 139, WHITE, 0);
        PROFILE.draw(ui, g, tr("profile"), !ui.history && !ui.stamps);
        HISTORY.draw(ui, g, tr("history"), ui.history);
        GIFTS.draw(ui, g, tr("letters"), ui.stamps);
        ui.partnerSearch.render(g, ui.mx, ui.my, partial);
        SEARCH.draw(ui, g, tr("searchGo"), false);
        ORDER.draw(ui, g, tr("order." + order.name().toLowerCase(Locale.ROOT)), false);
        CARRIED.draw(ui, g, tr("carriedOnly"), carried);
        SENT.draw(ui, g, tr("sentOnly"), sent);
        g.fill(164, 55, 363, 224, WHITE);
        if (rows.isEmpty()) {
            ui.label(g, tr("none"), 14, 133, 139, BLUE);
        } else {
            ui.partnerIndex = Math.clamp(ui.partnerIndex, 0, rows.size() - 1);
            list(g, rows);
            var row = rows.get(ui.partnerIndex);
            if (ui.stamps) {
                gifts(g, row);
            } else if (ui.history) {
                history(g, row);
            } else {
                profile(g, row);
            }
            int absolute =
                    ui.progress.cursor().partner()
                                    / TabletPlatform.PARTNERS
                                    * TabletPlatform.PARTNERS
                            + ui.partnerIndex
                            + 1;
            PREV.draw(ui, g, literal("‹"), false);
            ui.label(
                    g,
                    literal(absolute + " / " + ui.progress.cursor().partners()),
                    40,
                    239,
                    87,
                    WHITE);
            NEXT.draw(ui, g, literal("›"), false);
        }
        BACK.draw(ui, g, tr("back"), false);
        ADOPT.draw(ui, g, tr("adoptButton"), false);
    }

    boolean partnerClick(int button) {
        if (button != 0) {
            return true;
        }
        if (ui.adoptionMode > 0) {
            return adoptionClick();
        }
        if (ui.deleteMode > 0) {
            return deleteClick();
        }
        var rows = ui.progress.companions();
        if (!ui.history
                && !ui.stamps
                && !rows.isEmpty()
                && !rows.get(ui.partnerIndex).getBoolean("away")
                && STAR.hit(ui)) {
            ui.partnerAction("star", rows.get(ui.partnerIndex).getString("fullSerial"));
            return true;
        }
        if (!ui.history
                && !ui.stamps
                && !rows.isEmpty()
                && rows.get(ui.partnerIndex).getBoolean("managed")
                && LOCATE.hit(ui)) {
            try {
                TabletPlatform.locate(
                        UUID.fromString(rows.get(ui.partnerIndex).getString("fullSerial")));
                Minecraft.getInstance().setScreen(null);
            } catch (IllegalArgumentException ignored) {
                // Keep the tablet open if the supplied serial cannot be located.
            }
            return true;
        }
        if (!ui.history
                && !ui.stamps
                && !rows.isEmpty()
                && !rows.get(ui.partnerIndex).getBoolean("away")
                && ERASE.hit(ui)) {
            ui.partnerSearch.setFocused(false);
            ui.deleteSerial = rows.get(ui.partnerIndex).getString("fullSerial");
            ui.deleteMode = 1;
            return true;
        }
        if (!ui.history
                && !ui.stamps
                && !rows.isEmpty()
                && rows.get(ui.partnerIndex).getBoolean("canRetire")
                && RETIRE.hit(ui)) {
            ui.partnerSearch.setFocused(false);
            ui.deleteSerial = rows.get(ui.partnerIndex).getString("fullSerial");
            ui.deleteMode = 2;
            return true;
        }
        if (ADOPT.hit(ui)) {
            var stack =
                    Minecraft.getInstance().player == null
                            ? ItemStack.EMPTY
                            : Minecraft.getInstance().player.getOffhandItem();
            boolean plain =
                    dev.bapp.TabletAccess.standard(stack) && ui.progress.offhand().startsWith("+");
            if (plain
                    || TabletPlatform.ADOPT_NUMBERED
                            && stack.getCount() == 1
                            && TabletAccess.id(stack) != null) {
                ui.adoptionSerial =
                        plain ? ui.progress.offhand() : TabletAccess.id(stack).toString();
                ui.adoptionRole =
                        net.minecraft.core.registries.BuiltInRegistries.ITEM
                                .getKey(stack.getItem())
                                .getPath();
                ui.adoptionMode = 1;
            } else if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(tr("adoptMissing"), true);
            }
            ui.partnerSearch.setFocused(false);
            return true;
        }
        ui.partnerSearch.setFocused(ui.hit(9, 32, 111, 17));
        if (BACK.hit(ui)) {
            ui.partners = false;
        } else if (GIFTS.hit(ui)) {
            ui.stamps = true;
            ui.history = false;
            ui.memoryPage = 0;
        } else if (PROFILE.hit(ui)) {
            ui.stamps = false;
            ui.history = false;
        } else if (HISTORY.hit(ui)) {
            ui.stamps = false;
            ui.history = true;
            ui.memoryPage = 0;
        } else if (SEARCH.hit(ui)) {
            request(0);
        } else if (ORDER.hit(ui)) {
            order = Order.values()[(order.ordinal() + 1) % Order.values().length];
            request(0);
        } else if (CARRIED.hit(ui)) {
            carried = !carried;
            request(0);
        } else if (SENT.hit(ui)) {
            sent = !sent;
            request(0);
        } else if (ui.hit(9, 32, 111, 17)) {
            ui.partnerSearch.setFocused(true);
            ui.partnerSearch.mouseClicked(ui.mx, ui.my, button);
        } else if (ui.hit(9, ROW_Y, 148, ROWS * ROW_H) && !ui.progress.companions().isEmpty()) {
            int row = ui.partnerListStart + (ui.my - ROW_Y) / ROW_H;
            if (row < ui.progress.companions().size()) {
                ui.partnerIndex = row;
                ui.memoryPage = 0;
                ui.yaw = 0;
                if (!ui.history && !ui.stamps) {
                    milestone(ui.progress.companions().get(row));
                }
            }
        } else if (ui.hit(168, 204, 26, 17) && (ui.history || ui.stamps)) {
            ui.memoryPage--;
        } else if (ui.hit(329, 204, 26, 17) && (ui.history || ui.stamps)) {
            ui.memoryPage++;
        } else if (PREV.hit(ui)) {
            ui.changePartner(-1);
        } else if (NEXT.hit(ui)) {
            ui.changePartner(1);
        } else if (!ui.history && !ui.stamps && COPY.hit(ui) && !rows.isEmpty()) {
            Minecraft.getInstance()
                    .keyboardHandler
                    .setClipboard(
                            ui.progress.companions().get(ui.partnerIndex).getString("fullSerial"));
        } else if (ui.hit(164, 55, 199, 169) && !ui.history && !ui.stamps) {
            ui.dragging = ui.hit(170, 61, 59, 57);
        }
        return true;
    }

    private boolean deleteClick() {
        if (ui.deleteMode == 5) {
            return true;
        }
        if (ui.hit(76, 169, 96, 22)) {
            waiting = null;
            ui.deleteMode = 0;
            ui.deleteTicket = "";
            return true;
        }
        if (!ui.hit(200, 169, 96, 22)) {
            return true;
        }
        if (ui.deleteMode == 1) {
            ui.deleteMode = 5;
            submit("erase", ui.deleteSerial, "");
        } else if (ui.deleteMode == 2) {
            ui.deleteMode = 3;
            submit("prepare", ui.deleteSerial, "");
        } else if (ui.deleteMode == 4) {
            ui.deleteMode = 5;
            submit("confirm", ui.deleteSerial, ui.deleteTicket);
        }
        return true;
    }

    private boolean adoptionClick() {
        if (ui.adoptionMode == 2) {
            return true;
        }
        if (ui.hit(76, 169, 96, 22)) {
            ui.adoptionMode = 0;
            return true;
        }
        if (ui.hit(200, 169, 96, 22)) {
            ui.adoptionMode = 2;
            submit("adopt", ui.adoptionSerial, "");
        }
        return true;
    }

    void adoptionDialog(GuiGraphics g) {
        g.fill(0, 0, W, H, 0xb0081d32);
        g.fill(37, 62, 335, 202, WHITE);
        g.fill(37, 62, 335, 84, 0xff173958);
        ui.label(g, tr("adoptTitle"), 46, 69, 280, WHITE);
        if (ui.adoptionMode == 1) {
            ui.label(g, tr("adoptDetected"), 50, 96, 272, BLUE);
            ui.label(g, ui.name(ui.adoptionRole), 50, 117, 272, INK);
            ui.paragraph(g, tr("adoptDetails"), 50, 135, 272, 27, true);
        } else {
            ui.label(g, tr("adopting"), 50, 117, 272, BLUE);
        }
        ui.cardButton(g, 76, 169, 96, tr("cancel"), false);
        ui.cardButton(g, 200, 169, 96, tr("adoptConfirm"), true);
    }

    void deleteDialog(GuiGraphics g) {
        g.fill(0, 0, W, H, 0xb0081d32);
        g.fill(37, 62, 335, 202, WHITE);
        g.fill(37, 62, 335, 84, ui.deleteMode >= 2 ? 0xffb72e50 : 0xff173958);
        String title =
                switch (ui.deleteMode) {
                    case 1 -> "eraseTitle";
                    case 2, 3 -> "retireTitle";
                    case 4 -> "retireFinalTitle";
                    default -> "deleting";
                };
        ui.label(g, tr(title), 45, 67, 280, WHITE);
        if (ui.deleteMode == 1) {
            ui.label(g, tr("eraseWarning"), 48, 96, 273, INK);
            ui.paragraph(g, tr("eraseDetails"), 48, 117, 272, 42);
        } else if (ui.deleteMode == 2 || ui.deleteMode == 3) {
            ui.label(g, tr("retireWarning"), 48, 96, 273, 0xffb72e50);
            ui.paragraph(g, tr("retireDetails"), 48, 117, 272, 42);
        } else if (ui.deleteMode == 4) {
            ui.label(g, tr("retireFinalWarning"), 48, 96, 273, 0xffb72e50);
            ui.paragraph(g, tr("retireFinalDetails"), 48, 117, 272, 42);
        } else {
            ui.label(g, tr("deleting"), 48, 115, 273, BLUE);
        }
        ui.cardButton(g, 76, 169, 96, tr("cancel"), false);
        ui.cardButton(
                g,
                200,
                169,
                96,
                tr(
                        ui.deleteMode == 4
                                ? "confirmRetire"
                                : ui.deleteMode == 2 ? "continue" : "eraseConfirm"),
                ui.deleteMode >= 2);
    }

    public static void deleteReply(Management packet) {
        var mc = Minecraft.getInstance();
        boolean profileAction =
                switch (packet.action()) {
                    case "starred", "unstarred" -> true;
                    default -> false;
                };
        if (!(mc.screen instanceof TabletScreen ui) || !ui.partners) {
            return;
        }
        var page = ui.partnerPage;
        if (!profileAction) {
            page.checkTimeout();
            if (page.waiting == null || !page.waiting.accepts(packet)) {
                return;
            }
            page.waiting = null;
        }
        if (packet.action().equals("adopted") || packet.action().equals("adopt_failed")) {
            if (ui.adoptionMode != 2) {
                return;
            }
            ui.adoptionMode = 0;
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        tr(packet.action().equals("adopted") ? "adoptDone" : "adoptFailed"), true);
            }
            ui.partnerPage.request(0);
            return;
        }
        switch (packet.action()) {
            case "starred", "unstarred" -> {
                ui.partnerPage.request(0);
            }
            case "ticket" -> {
                if (ui.deleteMode == 3) {
                    ui.deleteTicket = packet.ticket();
                    ui.deleteMode = 4;
                }
            }
            case "erased", "released" -> {
                if (ui.deleteMode != 5) {
                    return;
                }
                ui.deleteMode = 0;
                ui.deleteTicket = "";
                ui.tip =
                        Component.translatable(
                                Bapp.ID
                                        + (packet.action().equals("erased")
                                                ? ".album.eraseDone"
                                                : ".album.retireDone"));
                ui.partnerPage.request(0);
            }
            default -> {
                if (ui.deleteMode == 0) {
                    return;
                }
                ui.deleteMode = 0;
                ui.deleteTicket = "";
                if (mc.player != null) {
                    mc.player.displayClientMessage(tr("deleteFailed"), true);
                }
            }
        }
    }
}
