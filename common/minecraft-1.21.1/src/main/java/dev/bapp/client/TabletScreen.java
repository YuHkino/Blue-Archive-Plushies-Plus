package dev.bapp.client;

import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.TabletRequests.*;
import dev.bapp.TabletRoster.Filter;
import dev.bapp.TabletView.Reply;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.lwjgl.glfw.GLFW;

public final class TabletScreen extends Screen {
    static final int W = 372, H = 256, INK = 0xff173958, BLUE = 0xff156292, WHITE = 0xffffffff;
    private static final ResourceLocation PANEL =
            ResourceLocation.fromNamespaceAndPath(Bapp.ID, "textures/gui/schale_tablet.png");
    final TabletRoster roster;
    final TabletView progress;
    final Map<String, ItemStack> dolls = new HashMap<>();
    final ItemStack station = new ItemStack(TabletAccess.station()),
            pattern = new ItemStack(TabletAccess.pattern());
    final ItemStack wool = new ItemStack(Items.WHITE_WOOL), thread = new ItemStack(Items.STRING);
    float scale, yaw;
    int left, top, mx, my;
    boolean dragging, help;
    Component tip;
    private net.minecraft.client.gui.components.EditBox search;
    net.minecraft.client.gui.components.EditBox partnerSearch;
    String partnerQuery = "";
    private final String featuredRole;
    private final int totalPartners;
    int deleteMode;
    String deleteSerial = "", deleteTicket = "";
    int adoptionMode;
    String adoptionSerial = "", adoptionRole = "";
    int partnerListStart;
    final Set<String> favorites = new LinkedHashSet<>(TabletPlatform.favorites());

    private final MailPage mailPage = new MailPage(this);
    final PartnerPage partnerPage = new PartnerPage(this);

    @Override
    public void tick() {
        super.tick();
        partnerPage.checkTimeout();
        mailPage.checkTimeout();
    }

    private final DirectoryPage directoryPage = new DirectoryPage(this);
    private final StudentPage student = new StudentPage(this);
    boolean home = true;

    @Override
    public void removed() {
        student.close();
        super.removed();
    }

    long opened;
    private static final String[] NAV = {
        "roster", "partners", "compose", "office", "goals", "preferences"
    };
    private static final ResourceLocation[] APP_ICONS =
            Arrays.stream(NAV)
                    .map(
                            key ->
                                    ResourceLocation.fromNamespaceAndPath(
                                            Bapp.ID, "textures/gui/apps/" + key + ".png"))
                    .toArray(ResourceLocation[]::new);
    static final int[] ACCENT = {
        0xff24a7ec, 0xffff87aa, 0xfffaac4a, 0xff21bfbc, 0xff867de7, 0xff5280aa
    };

    private void homePage(GuiGraphics g) {
        g.fillGradient(0, 0, W, H, 0xff194575, 0xff3d95bc);
        for (int y = 30; y < 228; y++) {
            int x = 166 - (y - 30) / 3;
            g.fill(x, y, W, y + 1, 0xffdaf3fc);
            g.fill(x - 6, y, x - 3, y + 1, 0xff4bd4e5);
        }
        g.fill(0, 0, W, 30, INK);
        g.fill(0, 228, W, H, INK);
        label(g, literal("S C H A L E"), 9, 11, 76, WHITE);
        label(g, title, 95, 11, 180, 0xff9df7ff);
        cardButton(g, 340, 6, 23, literal("×"), false);
        String role = featuredRole;
        label(g, tr("day", minecraft.level.getDayTime() / 24000 + 1), 12, 48, 107, 0xffb0fcff);
        g.fill(16, 61, 115, 62, 0xff69cdeb);
        float elapsed = (net.minecraft.Util.getMillis() - opened) / 1000f;
        doll(g, role, 66, 115, 83, 0);
        label(g, name(role), 9, 171, 109, WHITE);
        int count = progress.collected().size();
        label(g, tr("count", count, roster.total()), 12, 193, 101, 0xffc4fbff);
        g.fill(16, 208, 111, 211, 0xff32678e);
        g.fill(16, 208, 16 + 95 * count / Math.max(1, roster.total()), 211, 0xff6df7ea);
        for (int i = 0; i < NAV.length; i++) {
            int x = 162 + 66 * (i % 3), y = 47 + 87 * (i / 3);
            boolean hot = hit(x, y, 61, 76);
            int offset = (int) (Math.max(0, 1 - elapsed * 6) * 5);
            y += offset;
            g.fill(x, y + 3, x + 61, y + 78, 0xff9fcddd);
            g.fill(x, y, x + 61, y + 76, hot ? 0xfff2fdff : WHITE);
            g.fill(x, y, x + 61, y + 4, ACCENT[i]);
            g.fill(x + 5, y + 8, x + 56, y + 53, hot ? 0xffc6f3fa : 0xffeaf6fc);
            g.blit(APP_ICONS[i], x + 10, y + 10, 40, 40, 0f, 0f, 120, 120, 120, 120);
            label(g, tr(NAV[i]), x + 2, y + 59, 57, INK);
            if (i == 3 && progress.cursor().homeMessages() > 0) {
                g.fill(x + 42, y + 5, x + 60, y + 19, 0xfff56484);
                label(g, literal("" + progress.cursor().homeMessages()), x + 43, y + 8, 16, WHITE);
            }
        }
        label(g, tr("patterns", progress.learned().size(), roster.total()), 8, 238, 165, WHITE);
        label(g, tr("partners").copy().append("  " + totalPartners), 182, 238, 180, 0xff94edff);
    }

    void officeIcon(GuiGraphics g, int x, int y, int size) {
        g.blit(APP_ICONS[3], x, y, size, size, 0f, 0f, 120, 120, 120, 120);
    }

    private void goHome() {
        mailPage.cancel();
        home = true;
        partners = desk = composing = history = stamps = confirm = false;
        search.setFocused(false);
        partnerSearch.setFocused(false);
        target.setFocused(false);
        note.setFocused(false);
        opened = net.minecraft.Util.getMillis();
        reset();
    }

    private boolean launch(int button) {
        if (button != 0) {
            return true;
        }
        if (hit(340, 6, 23, 17)) {
            onClose();
            return true;
        }
        for (int i = 0; i < NAV.length; i++) {
            if (hit(162 + 66 * (i % 3), 47 + 87 * (i / 3), 61, 76)) {
                if (i == 4) {
                    if (minecraft.getConnection() != null) {
                        minecraft.setScreen(
                                new net.minecraft.client.gui.screens.advancements
                                        .AdvancementsScreen(
                                        minecraft.getConnection().getAdvancements(), this));
                    }
                } else if (i == 5) {
                    minecraft.setScreen(new TabletSettingsScreen(this));
                } else {
                    home = false;
                    partners = i == 1;
                    if (partners) {
                        partnerPage.enter();
                    }
                    desk = i >= 2;
                    composing = i == 2;
                    if (desk && !composing) {
                        mailPage.enter();
                    }
                }
                return true;
            }
        }
        return true;
    }

    boolean desk, composing, stamps, confirm;
    int rowIndex, color;
    net.minecraft.client.gui.components.EditBox target, note;
    static final int[] RIBBON = {0xff22b7ef, 0xffff83ad, 0xff52daba, 0xffb495ff};

    public static void open(TabletView data) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (data.reply() == Reply.OPEN) {
            mc.setScreen(new TabletScreen(data));
            return;
        }
        // A delayed reply must not reopen the tablet or replace another mod's screen.
        if (!(mc.screen instanceof TabletScreen old)) {
            return;
        }
        data = data.mergePage(old.progress);
        if (data.reply() == Reply.PARTNERS) {
            if (!old.partners
                    || old.deleteMode > 0
                    || old.adoptionMode > 0
                    || !old.partnerPage.accepts(data.cursor().request())) {
                return;
            }
            var next = new TabletScreen(data);
            next.home = false;
            next.partners = true;
            next.history = old.history;
            next.stamps = old.stamps;
            next.partnerIndex = data.cursor().partner() % TabletPlatform.PARTNERS;
            next.partnerListStart = Math.max(0, next.partnerIndex - 3);
            next.partnerPage.restore(old.partnerPage);
            next.partnerQuery = old.partnerSearch.getValue();
            mc.setScreen(next);
            return;
        }
        if (!old.desk || !old.mailPage.accepts(data)) {
            return;
        }
        var screen = new TabletScreen(data);
        if (data.reply() == Reply.MAIL) {
            screen.mailPage.restore(old.mailPage);
            screen.partnerPage.restore(old.partnerPage);
            screen.partnerQuery = old.partnerSearch.getValue();
        }
        screen.home = false;
        screen.desk = true;
        screen.rowIndex =
                data.reply() == Reply.MAIL
                        ? data.cursor().mail() % TabletPlatform.MAIL
                        : Math.min(old.rowIndex, Math.max(0, data.desk().size() - 1));
        mc.setScreen(screen);
        if (data.reply() != Reply.DONE) {
            screen.composing = old.composing;
            screen.target.setValue(old.target.getValue());
            screen.note.setValue(old.note.getValue());
            screen.color = old.color;
        }
    }

    private void bezel(GuiGraphics g) {
        g.fill(-7, -7, W + 7, H + 7, 0xff829fb9);
        g.fill(-6, -6, W + 6, H + 6, 0xff101f35);
        g.fill(144, H + 2, 228, H + 3, 0xffa8cedf);
        g.fill(185, -4, 188, -2, 0xff467b9d);
        g.fill(W + 6, 45, W + 8, 70, 0xff47d8f9);
    }

    boolean partners, history;
    int partnerIndex, memoryPage;

    void changePartner(int step) {
        var cursor = progress.cursor();
        if (progress.companions().isEmpty() || cursor.partners() == 0) {
            return;
        }
        int next =
                Math.clamp(
                        cursor.partner() / TabletPlatform.PARTNERS * TabletPlatform.PARTNERS
                                + partnerIndex
                                + step,
                        0,
                        cursor.partners() - 1);
        if (next
                == cursor.partner() / TabletPlatform.PARTNERS * TabletPlatform.PARTNERS
                        + partnerIndex) {
            return;
        }
        if (next / TabletPlatform.PARTNERS == cursor.partner() / TabletPlatform.PARTNERS) {
            partnerIndex = next % TabletPlatform.PARTNERS;
        } else {
            partnerPage.request(next);
        }
        memoryPage = 0;
        yaw = 0;
        if (partnerIndex < partnerListStart || partnerIndex >= partnerListStart + 7) {
            partnerListStart = Math.max(0, partnerIndex - 3);
        }
    }

    void cardButton(GuiGraphics g, int x, int y, int w, Component text, boolean active) {
        g.fill(x, y, x + w, y + 17, active ? 0xff63e5eb : hit(x, y, w, 17) ? BLUE : 0xff305477);
        label(g, text, x + 3, y + 4, w - 6, active ? INK : WHITE);
    }

    private void refine(TabletRoster.School school) {
        String q = search.getValue().strip().toLowerCase(Locale.ROOT);
        roster.refine(
                school,
                id ->
                        q.isEmpty()
                                || id.contains(q)
                                || name(id).getString().toLowerCase(Locale.ROOT).contains(q),
                favorites);
        reset();
    }

    private void toolbar(GuiGraphics g, float partial) {
        g.fill(0, 230, W, H, INK);
        search.render(g, mx, my, partial);
        g.fill(168, 235, 266, 251, hit(168, 235, 98, 16) ? BLUE : 0xff31547b);
        label(g, tr(roster.school().name().toLowerCase(Locale.ROOT)), 170, 239, 94, WHITE);
        String id = roster.selected();
        if (id != null) {
            g.fill(271, 235, 364, 251, hit(271, 235, 93, 16) ? 0xffffefac : 0xffffd55b);
            label(g, tr(favorites.contains(id) ? "unstar" : "star"), 273, 239, 89, INK);
        }
    }

    TabletScreen(TabletView data) {
        super(TabletAccess.tablet().asItem().getDescription());
        progress = data;
        totalPartners = data.cursor().homeTotal();
        String role = data.cursor().featured();
        if (role.isEmpty() && !data.companions().isEmpty()) {
            role =
                    data.companions().stream()
                            .filter(r -> r.getBoolean("starred"))
                            .findFirst()
                            .orElse(data.companions().getFirst())
                            .getString("role");
        }
        featuredRole = TabletAccess.roles().contains(role) ? role : "hoshino";
        roster = new TabletRoster(data);
    }

    ItemStack preview(String id) {
        return dolls.computeIfAbsent(
                id,
                k -> TabletAccess.roles().contains(k) ? TabletAccess.preview(k) : ItemStack.EMPTY);
    }

    @Override
    protected void init() {
        opened = net.minecraft.Util.getMillis();
        scale = Math.min(1.5f, Math.min(width / (W + 20f), height / (H + 20f)));
        if (scale > 1 && scale < 1.5f) {
            scale = 1;
        }
        left = Math.round((width - W * scale) / 2);
        top = Math.round((height - H * scale) / 2);
        String old = search == null ? "" : search.getValue();
        search =
                new net.minecraft.client.gui.components.EditBox(
                        font, 9, 235, 153, 16, tr("search"));
        target =
                new net.minecraft.client.gui.components.EditBox(
                        font, 156, 59, 194, 17, target, tr("recipient"));
        String draft = note == null ? "" : note.getValue();
        note =
                new net.minecraft.client.gui.components.EditBox(
                        font, 156, 99, 194, 17, tr("message"));
        target.setMaxLength(16);
        note.setMaxLength(80);
        note.setValue(draft);
        confirm = false;
        search.setHint(tr("search"));
        search.setMaxLength(48);
        search.setValue(old);
        search.setResponder(query -> refine(roster.school()));
        String previousPartner = partnerSearch == null ? partnerQuery : partnerSearch.getValue();
        partnerSearch =
                new net.minecraft.client.gui.components.EditBox(
                        font, 9, 32, 111, 17, tr("partnerSearch"));
        partnerSearch.setHint(tr("partnerSearch"));
        partnerSearch.setMaxLength(48);
        partnerSearch.setValue(previousPartner);
        partnerQuery = previousPartner;
        refine(roster.school());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static Component tr(String key, Object... args) {
        return Component.translatable(Bapp.ID + ".album." + key, args);
    }

    static Component literal(String value) {
        return Component.literal(value);
    }

    Component name(String id) {
        return TabletRoster.name(id, preview(id));
    }

    void partnerAction(String action, String serial) {
        partnerSearch.setFocused(false);
        TabletPlatform.manage(new Management(action, serial, "", 0));
    }

    private void mouse(double x, double y) {
        mx = (int) Math.floor((x - left) / scale);
        my = (int) Math.floor((y - top) / scale);
    }

    boolean hit(int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    void label(GuiGraphics g, Component text, int x, int y, int w, int color) {
        label(g, text, x, y, w, color, .5f);
    }

    void label(GuiGraphics g, Component text, int x, int y, int w, int color, float alignment) {
        float size = Math.max(1, font.width(text));
        float fit = Math.min(1, w / size);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + (w - size * fit) * alignment, y + (1 - fit) * 4, 0);
        pose.scale(fit, fit, 1);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    void paragraph(GuiGraphics g, Component text, int x, int y, int w, int h) {
        paragraph(g, text, x, y, w, h, false);
    }

    void paragraph(GuiGraphics g, Component text, int x, int y, int w, int h, boolean centered) {
        float fit = 1;
        var lines = font.split(text, w);
        while (lines.size() * 10 * fit > h && fit > .45f) {
            fit -= .05f;
            lines = font.split(text, (int) (w / fit));
        }
        g.pose().pushPose();
        g.pose().translate(x, centered ? y + (h - lines.size() * 10 * fit) / 2 : y, 0);
        g.pose().scale(fit, fit, 1);
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            int left = centered ? Math.round((w / fit - font.width(line)) / 2) : 0;
            g.drawString(font, line, left, i * 10, INK, false);
        }
        g.pose().popPose();
    }

    void beginClip(GuiGraphics g, int x, int y, int right, int bottom) {
        // In 1.21.1 GuiGraphics scissors use screen coordinates, independent of the tablet pose.
        g.flush();
        g.enableScissor(
                left + Math.round(x * scale),
                top + Math.round(y * scale),
                left + Math.round(right * scale),
                top + Math.round(bottom * scale));
    }

    void clippedDoll(GuiGraphics g, String id, int x, int y, int right, int bottom, float size) {
        beginClip(g, x, y, right, bottom);
        try {
            doll(g, id, (x + right + 1) / 2, (y + bottom + 1) / 2, size, yaw);
        } finally {
            g.disableScissor();
        }
    }

    void doll(GuiGraphics g, String id, int cx, int cy, float size, float angle) {
        var stack = preview(id);
        if (stack == null || stack.isEmpty()) {
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        // GuiGraphics draws at z=150. Rotate around the model center, not the screen origin.
        pose.translate(cx, cy, 150);
        if (angle != 0) {
            pose.mulPose(Axis.YP.rotationDegrees(angle));
        }
        pose.scale(size / 16, size / 16, size / 16);
        pose.translate(0, 0, -150);
        g.renderItem(stack, -8, -8);
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        mouse(x, y);
        tip = null;
        g.fill(0, 0, width, height, 0xa0102136);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(-2, -2, W + 2, H + 3, 0x660a2440);
        bezel(g);
        if (home || partners || desk || student.open) {
            if (student.open) {
                student.draw(g);
            } else if (home) {
                homePage(g);
            } else if (desk) {
                mailPage.deskPage(g, partial);
            } else {
                partnerPage.companionPage(g, partial);
            }
            if (partners && (deleteMode > 0 || adoptionMode > 0)) {
                tip = null;
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                if (adoptionMode > 0) {
                    partnerPage.adoptionDialog(g);
                } else {
                    partnerPage.deleteDialog(g);
                }
                g.pose().popPose();
            }
            g.pose().popPose();
            if (tip != null) {
                g.renderTooltip(font, font.split(tip, Math.min(200, width / 2)), x, y);
            }
            return;
        }
        g.blit(PANEL, 0, 0, 0f, 0f, W, 230, W, 230);
        toolbar(g, partial);
        label(g, title, 29, 9, 72, WHITE);
        g.fill(106, 5, 122, 21, help || hit(106, 5, 16, 16) ? 0xff118ec5 : 0xff183c62);
        label(g, literal("?"), 106, 9, 16, WHITE);
        if (hit(106, 5, 16, 16)) {
            tip = tr("help");
        }
        int count = progress.collected().size(), total = roster.total();
        cardButton(g, 126, 5, 69, tr("partners"), true);
        cardButton(
                g,
                198,
                5,
                81,
                tr("office").copy().append(" " + progress.cursor().homeMessages()),
                false);
        label(g, literal(count + " / " + total), 282, 5, 55, WHITE);

        g.fill(282, 18, 338, 21, 0xff405775);
        g.fill(282, 18, 282 + 56 * count / Math.max(1, total), 21, 0xff48ebdf);
        if (hit(282, 2, 56, 23)) {
            tip = tr("patterns", progress.learned().size(), total);
        }
        directoryPage.directory(g);
        if (help) {
            directoryPage.guide(g);
        } else if (roster.selected() != null) {
            directoryPage.detail(g, roster.selected());
        } else {
            g.fill(191, 53, 363, 219, WHITE);
            label(g, tr("empty"), 196, 83, 161, INK);
            paragraph(g, tr("record"), 201, 113, 152, 75);
        }
        g.pose().popPose();
        if (tip != null) {
            g.renderTooltip(font, font.split(tip, Math.min(200, width / 2)), x, y);
        }
    }

    private void reset() {
        help = false;
        dragging = false;
        yaw = 0;
        directoryPage.resetFamily();
    }

    void jumpTo(String id) {
        search.setValue("");
        roster.jump(id);
        reset();
    }

    private void turn(int step) {
        if (roster.page() + step >= 0 && roster.page() + step < roster.pages()) {
            roster.turn(step);
            reset();
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mouse(x, y);
        if (student.open) {
            return student.click(button);
        }
        if (home) {
            return launch(button);
        }
        if (partners && (deleteMode > 0 || adoptionMode > 0)) {
            return partnerPage.partnerClick(button);
        }
        if (button == 0 && hit(144, H, 84, 7)) {
            goHome();
            return true;
        }
        if (desk) {
            return mailPage.deskClick(button);
        }
        if (partners) {
            return partnerPage.partnerClick(button);
        }
        if (button == 0 && hit(198, 5, 81, 17)) {
            search.setFocused(false);
            desk = true;
            reset();
            mailPage.enter();
            return true;
        }
        if (button == 0 && hit(126, 5, 69, 17)) {
            search.setFocused(false);
            partners = true;
            reset();
            partnerPage.enter();
            return true;
        }
        if (button == 0 && !help && roster.selected() != null && hit(286, 35, 71, 17)) {
            search.setFocused(false);
            student.enter();
            return true;
        }
        boolean typing = hit(9, 235, 153, 16);
        search.setFocused(typing);
        if (typing) {
            if (button == 1) {
                search.setValue("");
            } else {
                search.mouseClicked(mx, my, button);
            }
            return true;
        }
        if (hit(168, 235, 98, 16)) {
            var options = TabletRoster.School.values();
            refine(
                    options[
                            Math.floorMod(
                                    roster.school().ordinal() + (button == 1 ? -1 : 1),
                                    options.length)]);
            return true;
        }
        if (button == 0 && hit(271, 235, 93, 16) && roster.selected() != null) {
            String id = roster.selected();
            if (!favorites.add(id)) {
                favorites.remove(id);
            }
            TabletPlatform.favorites(favorites);

            refine(roster.school());
            return true;
        }
        if (button == 0 && hit(346, 0, 26, 26)) {
            goHome();
            return true;
        }
        if (!help && roster.selected() != null && hit(192, 52, 78, 74)) {
            if (button == 1) {
                yaw = 0;
            } else if (button == 0) {
                dragging = true;
            }
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (hit(106, 5, 16, 16)
                || (help && hit(340, 34, 23, 18))
                || (!help && roster.selected() != null && hit(194, 198, 21, 22))) {
            help = !help;
            dragging = false;
            return true;
        }
        for (var f : Filter.values()) {
            if (hit(8 + 35 * f.ordinal(), 34, 33, 16)) {
                roster.filter(f);
                reset();
                return true;
            }
        }
        for (int i = 0; i < roster.cards().size(); i++) {
            if (hit(8 + i % 4 * 44, 55 + i / 4 * 48, 42, 45)) {
                roster.select(i);
                reset();
                return true;
            }
        }
        if (!help && directoryPage.selectFamily()) {
            return true;
        }
        if (hit(8, 202, 32, 20)) {
            turn(-1);
            return true;
        }
        if (hit(150, 202, 32, 20)) {
            turn(1);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (student.open && button == 0) {
            mouse(x, y);
            if (student.details.drag(my)) {
                return true;
            }
        }
        if (partners && (deleteMode > 0 || adoptionMode > 0)) {
            return true;
        }
        if (!dragging || button != 0) {
            return false;
        }
        yaw = (yaw + (float) dx * 3 / scale) % 360;
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) {
            student.details.release();
        }
        dragging = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (student.open) {
            student.scroll(dy);
            return true;
        }
        if (home || partners && (deleteMode > 0 || adoptionMode > 0)) {
            return true;
        }
        if (desk) {
            if (dy != 0) {
                mailPage.deskTurn(dy > 0 ? -1 : 1);
            }
            return true;
        }
        if (partners && dy != 0) {
            if ((history || stamps) && mx >= 164) {
                memoryPage += dy > 0 ? -1 : 1;
            } else {
                changePartner(dy > 0 ? -1 : 1);
            }
            return true;
        }
        if (dy != 0) {
            turn(dy > 0 ? -1 : 1);
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (partners && (deleteMode > 0 || adoptionMode > 0)) {
            return true;
        }
        if (desk && composing) {
            return target.charTyped(c, mods) || note.charTyped(c, mods);
        }
        if (partners) {
            return partnerSearch.isFocused() && partnerSearch.charTyped(c, mods);
        }
        return search.isFocused() && search.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (student.open && student.key(key)) {
            return true;
        }
        if (student.open) {
            return super.keyPressed(key, scan, mods);
        }
        if (home) {
            return super.keyPressed(key, scan, mods);
        }
        if (partners && key == GLFW.GLFW_KEY_ESCAPE && partnerPage.leavePending()) {
            return true;
        }
        if (partners && adoptionMode > 0) {
            if (key == GLFW.GLFW_KEY_ESCAPE && adoptionMode == 1) {
                adoptionMode = 0;
                partnerSearch.setFocused(false);
            }
            return true;
        }
        if (partners && deleteMode > 0) {
            if (key == GLFW.GLFW_KEY_ESCAPE && deleteMode != 5) {
                deleteMode = 0;
                deleteTicket = "";
                partnerSearch.setFocused(false);
            }
            return true;
        }
        if (desk && composing && key == GLFW.GLFW_KEY_TAB) {
            boolean next = target.isFocused();
            target.setFocused(!next);
            note.setFocused(next);
            confirm = false;
            return true;
        }
        if (desk && key == GLFW.GLFW_KEY_ESCAPE) {
            if (confirm) {
                confirm = false;
            } else {
                goHome();
            }
            return true;
        }
        if (desk && composing && (target.isFocused() || note.isFocused())) {
            (target.isFocused() ? target : note).keyPressed(key, scan, mods);
            return true;
        }
        if (desk && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            mailPage.deskTurn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (partners && partnerSearch.isFocused()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                partnerSearch.setFocused(false);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                partnerSearch.setFocused(false);
                partnerPage.request(0);
                return true;
            }
            partnerSearch.keyPressed(key, scan, mods);
            return true;
        }
        if (partners && key == GLFW.GLFW_KEY_ESCAPE) {
            goHome();
            return true;
        }
        if (partners && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            changePartner(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (search.isFocused()) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                search.setFocused(false);
            } else {
                search.keyPressed(key, scan, mods);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && help) {
            help = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            goHome();
            return true;
        }
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
