package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.StudentCatalog.Profile;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** One continuous document in tablet coordinates. Wrap once per selection/resource reload. */
final class StudentDetails {
    private static final int TOP = 56, HEIGHT = 160, LINE = 12;

    private record Block(
            int y, boolean field, Component label, List<FormattedCharSequence> lines) {}

    private final List<Block> blocks = new ArrayList<>();
    private int limit, grab = -1;
    private double offset;

    void load(Profile profile) {
        release();
        blocks.clear();
        offset = 0;
        var font = Minecraft.getInstance().font;
        int y = 0;
        for (var field : profile.fields()) {
            var lines = font.split(Component.translatable(field.value()), 126);
            blocks.add(new Block(y, true, Component.translatable(field.label()), lines));
            y += Math.max(1, lines.size()) * LINE + 4;
        }
        for (var section : profile.sections()) {
            if (y > 0) {
                y += 6;
            }
            var lines = font.split(Component.translatable(section.value()), 198);
            blocks.add(new Block(y, false, Component.translatable(section.label()), lines));
            y += 16 + lines.size() * LINE;
        }
        limit = Math.max(0, y - HEIGHT);
    }

    private int thumb() {
        return Math.max(18, HEIGHT * HEIGHT / (HEIGHT + limit));
    }

    private int thumbTop() {
        return TOP + (int) Math.round(offset * (HEIGHT - thumb()) / limit);
    }

    void draw(TabletScreen ui, GuiGraphics g) {
        g.fill(140, 34, 144, 55, 0xff5ee5ea);
        ui.label(g, tr("file.basic"), 151, 40, 198, INK, 0);
        if (blocks.isEmpty()) {
            ui.label(g, tr("file.empty"), 148, 119, 208, BLUE);
            return;
        }
        ui.beginClip(g, 148, TOP, 350, TOP + HEIGHT);
        try {
            var font = Minecraft.getInstance().font;
            for (var block : blocks) {
                int y = TOP + block.y() - (int) Math.round(offset);
                if (y >= TOP + HEIGHT) {
                    break;
                }
                if (block.field()) {
                    g.fill(150, y, 215, y + 14, 0xffe5f4fd);
                    ui.label(g, block.label(), 152, y + 2, 61, BLUE);
                    y += 2;
                } else {
                    g.fill(150, y, 153, y + 11, 0xff5ee5ea);
                    ui.label(g, block.label(), 159, y, 189, INK, 0);
                    y += 16;
                }
                int start = Math.max(0, (TOP - y) / LINE);
                for (int i = start; i < block.lines().size() && y + i * LINE < TOP + HEIGHT; i++) {
                    g.drawString(
                            font,
                            block.lines().get(i),
                            block.field() ? 222 : 150,
                            y + i * LINE,
                            INK,
                            false);
                }
            }
        } finally {
            g.disableScissor();
        }
        if (limit > 0) {
            int top = thumbTop();
            g.fill(354, TOP, 358, TOP + HEIGHT, 0xffe5f4fd);
            g.fill(
                    354,
                    top,
                    358,
                    top + thumb(),
                    grab >= 0 || ui.hit(350, TOP, 12, HEIGHT) ? BLUE : 0xff54bfdc);
        }
    }

    void scroll(double amount) {
        offset = Math.clamp(offset + amount, 0, limit);
    }

    boolean key(int key) {
        switch (key) {
            case GLFW.GLFW_KEY_UP -> scroll(-LINE);
            case GLFW.GLFW_KEY_DOWN -> scroll(LINE);
            case GLFW.GLFW_KEY_PAGE_UP -> scroll(LINE - HEIGHT);
            case GLFW.GLFW_KEY_PAGE_DOWN -> scroll(HEIGHT - LINE);
            case GLFW.GLFW_KEY_HOME -> offset = 0;
            case GLFW.GLFW_KEY_END -> offset = limit;
            default -> {
                return false;
            }
        }
        return true;
    }

    void click(TabletScreen ui) {
        if (limit == 0 || !ui.hit(350, TOP, 12, HEIGHT)) {
            return;
        }
        int within = ui.my - thumbTop();
        grab = within >= 0 && within < thumb() ? within : thumb() / 2;
        if (grab != within) {
            drag(ui.my);
        }
    }

    boolean drag(int y) {
        if (grab < 0) {
            return false;
        }
        offset = Math.clamp((double) (y - TOP - grab) * limit / (HEIGHT - thumb()), 0, limit);
        return true;
    }

    void release() {
        grab = -1;
    }
}
