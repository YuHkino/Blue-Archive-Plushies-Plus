package dev.bapp.client;

import static dev.bapp.TabletAcademies.OPTIONS;
import static dev.bapp.client.TabletScreen.*;

import dev.bapp.TabletAcademies;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Keep the original forward/back clicks and offer a scrollable picker on the arrow. */
final class TabletAcademyMenu {
    private static final int LEFT = 118, WIDTH = 198, BOTTOM = 232, ROW = 18;
    private static final int ROWS = Math.min(9, OPTIONS.size());
    private static final int TOP = BOTTOM - ROWS * ROW;
    private final TabletScreen ui;
    private boolean open;
    private int first;
    private int cursor;

    TabletAcademyMenu(TabletScreen ui) {
        this.ui = ui;
    }

    void button(GuiGraphics g) {
        var selected = TabletAcademies.get(ui.roster.school());
        boolean hover = ui.hit(168, 235, 98, 16);
        g.fill(168, 235, 266, 251, hover || open ? BLUE : 0xff31547b);
        g.fill(249, 235, 266, 251, ui.hit(249, 235, 17, 16) ? BLUE : INK);
        ui.label(g, selected.label(), 171, 239, 75, WHITE);
        for (int i = 0; i < 4; i++) {
            int y = open ? 241 + i : 244 - i;
            g.fill(257 - i, y, 258 + i, y + 1, WHITE);
        }
        if (hover && !open) {
            ui.tip = selected.label();
        }
    }

    void overlay(GuiGraphics g) {
        if (!open) {
            return;
        }
        ui.tip = null;
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        g.fill(LEFT - 2, TOP - 2, LEFT + WIDTH + 2, BOTTOM + 2, INK);
        for (int row = 0; row < ROWS; row++) {
            var option = OPTIONS.get(first + row);
            int y = TOP + row * ROW;
            boolean hover = ui.hit(LEFT, y, WIDTH, ROW);
            boolean selected = option.id().equals(ui.roster.school());
            boolean focus = hover || first + row == cursor;
            g.fill(LEFT, y, LEFT + WIDTH, y + ROW, selected ? BLUE : focus ? 0xffcdedfc : WHITE);
            if (option.color() != 0) {
                g.fill(LEFT + 4, y + 4, LEFT + 8, y + ROW - 4, option.color());
            }
            ui.label(g, option.label(), LEFT + 12, y + 5, WIDTH - 21, selected ? WHITE : INK, 0);
            if (hover) {
                ui.tip = option.label();
            }
        }
        if (OPTIONS.size() > ROWS) {
            int track = BOTTOM - TOP;
            int height = Math.max(8, track * ROWS / OPTIONS.size());
            int y = TOP + (track - height) * first / (OPTIONS.size() - ROWS);
            g.fill(LEFT + WIDTH - 4, y, LEFT + WIDTH, y + height, 0xff38c7d9);
        }
        g.pose().popPose();
    }

    boolean click(int button) {
        if (open) {
            open = false;
            if (button == 0 && ui.hit(LEFT, TOP, WIDTH, BOTTOM - TOP)) {
                select(first + (ui.my - TOP) / ROW);
            }
            return true;
        }
        if (!ui.hit(168, 235, 98, 16)) {
            return false;
        }
        cursor = OPTIONS.indexOf(TabletAcademies.get(ui.roster.school()));
        if (button == 0 && ui.hit(249, 235, 17, 16)) {
            open = true;
            first = Math.clamp(cursor - ROWS / 2, 0, OPTIONS.size() - ROWS);
        } else if (button == 0 || button == 1) {
            select(Math.floorMod(cursor + (button == 1 ? -1 : 1), OPTIONS.size()));
        }
        return true;
    }

    private void select(int index) {
        open = false;
        ui.refine(OPTIONS.get(index).id());
    }

    boolean scroll(double dy) {
        if (!open) {
            return false;
        }
        first = Math.clamp(first - (int) Math.signum(dy), 0, OPTIONS.size() - ROWS);
        cursor = Math.clamp(cursor, first, first + ROWS - 1);
        return true;
    }

    boolean key(int key) {
        if (!open) {
            return false;
        }
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> open = false;
            case GLFW.GLFW_KEY_ENTER -> select(cursor);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                cursor = Math.floorMod(cursor + (key == GLFW.GLFW_KEY_UP ? -1 : 1), OPTIONS.size());
                first =
                        Math.clamp(
                                first,
                                Math.max(0, cursor - ROWS + 1),
                                Math.min(cursor, OPTIONS.size() - ROWS));
            }
        }
        return true;
    }
}
