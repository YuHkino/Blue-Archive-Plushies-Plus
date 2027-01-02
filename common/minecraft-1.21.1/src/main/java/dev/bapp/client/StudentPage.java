package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.TabletAcademies;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** A subpage, not a new Screen: preserve the user's search, filter and position on return. */
final class StudentPage {
    private final TabletScreen ui;
    private final VoicePage voices;
    final StudentDetails details = new StudentDetails();
    private String id;
    private boolean listening, owned;
    private int revision;
    boolean open;

    StudentPage(TabletScreen ui) {
        this.ui = ui;
        voices = new VoicePage(ui);
    }

    void enter() {
        open = true;
        listening = false;
        select();
    }

    void close() {
        open = false;
        details.release();
        ui.dragging = false;
        Feedback.stopPreview();
    }

    private void select() {
        revision = StudentResources.revision;
        id = ui.roster.selected();
        if (id == null) {
            close();
            return;
        }
        owned = ui.progress.collected().contains(id);
        ui.dragging = false;
        ui.yaw = 0;
        details.load(StudentResources.profile(id, ui.roster.base(id)));
        voices.reset(id, owned);
    }

    void draw(GuiGraphics g) {
        if (revision != StudentResources.revision || !id.equals(ui.roster.selected())) {
            select();
        }
        if (!open) {
            return;
        }
        g.fill(0, 0, W, H, INK);
        g.fill(0, 26, W, 230, 0xffe5f4fd);
        ui.cardButton(g, 8, 5, 79, tr("file.back"), false);
        ui.label(g, literal("S C H A L E"), 93, 9, 76, 0xff60ecf2);
        ui.cardButton(g, 176, 5, 92, tr("file.info"), !listening);
        ui.cardButton(g, 272, 5, 92, tr("file.voice"), listening);
        g.fill(8, 34, 132, 222, WHITE);
        g.fill(8, 34, 132, 148, 0xffcceefe);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 40; j++) {
                int x = 8 + i * 9 + j / 2;
                g.fill(x, 34 + j, x + 5, 35 + j, 0xffeffbff);
            }
        }
        g.fill(32, 134, 108, 136, 0xff99d9eb);
        ui.clippedDoll(g, id, 8, 34, 132, 148, 100);
        g.fill(8, 148, 132, 151, 0xff5ee5ea);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(70, 163, 0);
        pose.scale(1.5f, 1.5f, 1);
        ui.label(g, ui.name(id), -38, 0, 76, INK);
        pose.popPose();
        ui.label(g, TabletAcademies.get(ui.roster.academy(id)).label(), 12, 185, 116, BLUE);
        g.fill(38, 200, 102, 215, owned ? 0xffc9f9f5 : 0xffe2edf5);
        ui.label(g, tr(owned ? "owned" : "missing"), 39, 203, 62, owned ? 0xff137574 : BLUE);
        g.fill(140, 34, 364, 222, WHITE);
        if (listening) {
            voices.draw(g);
        } else {
            details.draw(ui, g);
        }
        ui.cardButton(g, 8, 235, 80, tr("file.prev"), false);
        ui.cardButton(g, 284, 235, 80, tr("file.next"), false);
        ui.label(
                g,
                literal((ui.roster.position() + 1) + " / " + ui.roster.filteredSize()),
                96,
                239,
                180,
                WHITE);
    }

    private void step(int d) {
        ui.roster.step(d);
        select();
    }

    void scroll(double delta) {
        if (delta == 0) {
            return;
        }
        if (listening) {
            voices.turn(delta > 0 ? -1 : 1);
        } else {
            details.scroll(-delta * 24);
        }
    }

    boolean key(int key) {
        if (!listening && details.key(key)) {
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> close();
            case GLFW.GLFW_KEY_LEFT -> step(-1);
            case GLFW.GLFW_KEY_RIGHT -> step(1);
            case GLFW.GLFW_KEY_PAGE_UP -> scroll(1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> scroll(-1);
            case GLFW.GLFW_KEY_SPACE -> {
                if (listening) {
                    voices.toggle();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    boolean click(int button) {
        if (button == 0) {
            details.release();
        }
        if (ui.hit(8, 34, 124, 114)) {
            if (button == 0) {
                ui.dragging = true;
            } else if (button == 1) {
                ui.yaw = 0;
            }
        }
        if (button != 0) {
            return true;
        }
        if (ui.hit(8, 5, 79, 17)) {
            close();
        } else if (ui.hit(176, 5, 92, 17)) {
            listening = false;
            Feedback.stopPreview();
        } else if (ui.hit(272, 5, 92, 17)) {
            listening = true;
        } else if (ui.hit(8, 235, 80, 17)) {
            step(-1);
        } else if (ui.hit(284, 235, 80, 17)) {
            step(1);
        } else if (listening) {
            voices.click();
        } else {
            details.click(ui);
        }
        return true;
    }
}
