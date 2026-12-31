package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.core.MusicWheel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** One shared ring and a scrollable overflow list. The server validates every selection. */
final class ActionWheelScreen extends Screen {
    private final ActionWheel offer;
    private final MusicWheel.Layout layout;
    private int cx, cy, outer, inner, focus = -1, offset;
    private boolean more;
    private static final int INK = 0xff102136, BLUE = 0xff53dcff, TEXT = 0xffe2f5ff;

    ActionWheelScreen(ActionWheel offer) {
        super(Component.translatable(Bapp.ID + ".motion.title"));
        this.offer = offer;
        layout = Motions.catalogue().wheel().layout(offer.target(), Motions.catalogue().capacity());
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(Bapp.ID + ".motion." + key, args);
    }

    private Component name(MusicWheel.Action action) {
        String key = Bapp.ID + ".motion.action." + action.id();
        return net.minecraft.client.resources.language.I18n.exists(key)
                ? Component.translatable(key)
                : Component.literal(action.id());
    }

    private boolean enabled(MusicWheel.Action action) {
        return action.clip() == null || MotionModels.compatible(offer.target(), action);
    }

    @Override
    protected void init() {
        cx = width / 2;
        cy = height / 2;
        outer = Math.max(20, Math.min(118, Math.min(width / 2 - 12, (height - 72) / 2)));
        inner = outer / 2;
    }

    private int visible() {
        return Math.max(1, Math.min(8, (height - 90) / 24));
    }

    private int listTop() {
        return cy - visible() * 12;
    }

    private int hit(double x, double y) {
        if (!more) {
            return layout.hit(x - cx, y - cy, inner, outer);
        }
        int row = (int) Math.floor((y - listTop()) / 24);
        return Math.abs(x - cx) <= Math.min(140, width / 2 - 10)
                        && row >= 0
                        && row < visible()
                        && offset + row < layout.more().size()
                ? offset + row
                : -1;
    }

    @Override
    public void mouseMoved(double x, double y) {
        focus = hit(x, y);
        super.mouseMoved(x, y);
    }

    private int color(int slot) {
        if (slot < 0) {
            return 0;
        }
        boolean selected =
                slot < layout.ring().size()
                        && layout.ring().get(slot).id().equals(offer.selected());
        return slot == focus ? 0xff365c7e : selected ? 0xff294967 : 0xff1b3652;
    }

    private void ring(GuiGraphics g) {
        int count = layout.slots();
        var buffer = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        double step = 2 * Math.PI / count, gap = Math.min(.025, step * .05);
        for (int slot = 0; slot < count; slot++) {
            double start = slot * step - step / 2 + gap, end = slot * step + step / 2 - gap;
            int accent =
                    slot < layout.ring().size()
                                    && !layout.ring().get(slot).id().equals(MusicWheel.DEFAULT)
                            ? 0xff000000 | Bapp.COLORS.getOrDefault(offer.target(), 0x53dcff)
                            : BLUE;
            arc(g, buffer, start, end, inner, outer, color(slot));
            arc(g, buffer, start, end, outer - 2, outer, accent);
            arc(g, buffer, start, end, inner, inner + 1, 0xff365573);
        }
        g.flush();
        for (int slot = 0; slot < count; slot++) {
            double angle = 2 * Math.PI * slot / count;
            int x = cx + (int) (Math.sin(angle) * outer * .76),
                    y = cy - (int) (Math.cos(angle) * outer * .76);
            boolean overflow = slot == layout.ring().size();
            var label = overflow ? text("more") : name(layout.ring().get(slot));
            int maxWidth = count <= 2 ? outer : Math.max(28, (int) (outer * 1.5 / count * 3));
            var lines = font.split(label, maxWidth);
            int lineY = y - Math.min(2, lines.size()) * font.lineHeight / 2;
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                g.drawCenteredString(
                        font,
                        lines.get(i),
                        x,
                        lineY + i * font.lineHeight,
                        !overflow && !enabled(layout.ring().get(slot)) ? 0xff7890a4 : TEXT);
            }
        }
        var item =
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                Bapp.ID, offer.target()));
        if (item.isPresent()) {
            float scale = inner * 1.5f / 16;
            g.pose().pushPose();
            g.pose().translate(cx - 8 * scale, cy - 8 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.renderItem(new ItemStack(item.get()), 0, 0);
            g.pose().popPose();
        }
    }

    private void arc(
            GuiGraphics g,
            com.mojang.blaze3d.vertex.VertexConsumer buffer,
            double start,
            double end,
            int low,
            int high,
            int color) {
        int steps = Math.max(4, (int) Math.ceil((end - start) * outer / 3));
        var matrix = g.pose().last().pose();
        for (int i = 0; i < steps; i++) {
            double a = start + (end - start) * i / steps,
                    b = start + (end - start) * (i + 1) / steps;
            buffer.addVertex(
                            matrix,
                            cx + (float) (Math.sin(a) * high),
                            cy - (float) (Math.cos(a) * high),
                            0)
                    .setColor(color);
            buffer.addVertex(
                            matrix,
                            cx + (float) (Math.sin(a) * low),
                            cy - (float) (Math.cos(a) * low),
                            0)
                    .setColor(color);
            buffer.addVertex(
                            matrix,
                            cx + (float) (Math.sin(b) * low),
                            cy - (float) (Math.cos(b) * low),
                            0)
                    .setColor(color);
            buffer.addVertex(
                            matrix,
                            cx + (float) (Math.sin(b) * high),
                            cy - (float) (Math.cos(b) * high),
                            0)
                    .setColor(color);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // The base screen applies background blur, so run it before drawing the wheel.
        super.render(g, mouseX, mouseY, partial);
        g.fill(0, 0, width, height, 0xd90d1b30);
        g.drawCenteredString(font, title, cx, 12, TEXT);
        g.drawCenteredString(font, text(offer.placed() ? "placed" : "offhand"), cx, 26, 0xff9ab7cf);
        if (more) {
            int half = Math.min(140, width / 2 - 10);
            for (int row = 0; row < visible() && offset + row < layout.more().size(); row++) {
                int index = offset + row, y = listTop() + row * 24;
                g.fill(cx - half, y, cx + half, y + 22, index == focus ? 0xff365c7e : INK);
                g.drawCenteredString(
                        font,
                        name(layout.more().get(index)),
                        cx,
                        y + 7,
                        enabled(layout.more().get(index)) ? TEXT : 0xff7890a4);
            }
        } else {
            ring(g);
        }
        var hovered =
                focus < 0
                        ? null
                        : more
                                ? layout.more().get(focus)
                                : focus < layout.ring().size() ? layout.ring().get(focus) : null;
        Component status =
                hovered == null
                        ? text(
                                "current",
                                name(
                                        Motions.catalogue()
                                                .wheel()
                                                .resolve(offer.target(), offer.selected())))
                        : !enabled(hovered)
                                ? text("incompatible")
                                : text(hovered.oneShot() ? "once" : "loop");
        g.drawCenteredString(font, status, cx, height - 31, BLUE);
        g.drawCenteredString(font, text("controls"), cx, height - 17, 0xffbedcef);
    }

    private void confirm(int index) {
        if (index < 0) {
            return;
        }
        if (!more && index == layout.ring().size()) {
            more = true;
            focus = -1;
            return;
        }
        var action = (more ? layout.more() : layout.ring()).get(index);
        if (!enabled(action)) {
            return;
        }
        ActionWheel.send(offer.token(), action.id());
        onClose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 1) {
            if (more) {
                more = false;
                focus = -1;
            } else {
                onClose();
            }
            return true;
        }
        if (button == 0) {
            confirm(hit(x, y));
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (more) {
            offset =
                    Math.clamp(
                            offset - (int) Math.signum(vertical),
                            0,
                            Math.max(0, layout.more().size() - visible()));
            focus = -1;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_UP
                || key == GLFW.GLFW_KEY_LEFT
                || key == GLFW.GLFW_KEY_DOWN
                || key == GLFW.GLFW_KEY_RIGHT) {
            int count = more ? layout.more().size() : layout.slots();
            boolean previous = key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT;
            focus =
                    focus < 0
                            ? (previous ? count - 1 : 0)
                            : Math.floorMod(focus + (previous ? -1 : 1), count);
            if (more) {
                offset =
                        Math.clamp(
                                focus - visible() + 1,
                                0,
                                Math.max(0, layout.more().size() - visible()));
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            confirm(focus);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
