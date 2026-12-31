package dev.bapp.client;

import dev.bapp.*;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** A locator reply belongs to this client world, never to entity IDs in a later world. */
final class LocateClient {
    private static CompanionLocate active;
    private static UUID serial;
    private static long expires;
    private static ClientLevel world;

    static void receive(CompanionLocate packet) {
        if (!packet.reply()) {
            return;
        }
        if (packet.state().equals("clear")) {
            if (active != null && active.serial().equals(packet.serial())) {
                clear();
            }
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().toString().equals(packet.world())) {
            return;
        }
        serial = UUID.fromString(packet.serial());
        active = packet;
        world = level;
        expires = Util.getMillis() + (packet.state().equals("found") ? 2400 : 3000);
    }

    static void clear() {
        active = null;
        serial = null;
        world = null;
    }

    static void tick(Minecraft mc) {
        if (active != null
                && (mc.level != world
                        || mc.player == null
                        || !mc.player.isAlive()
                        || Util.getMillis() >= expires && !mc.isPaused())) {
            clear();
        }
    }

    static CompanionLocate current() {
        return Minecraft.getInstance().level == world ? active : null;
    }

    static boolean matches(ItemStack stack) {
        return serial != null && active != null && Companions.contains(stack, serial);
    }

    // Foreground coordinates are already translated to the current menu. Resolve the
    // actual stack each frame: hotbar, armor, creative and double chests all remap slots.
    static void renderSlots(ContainerScreenEvent.Render.Foreground event) {
        if (current() == null || !Feedback.LOCATE_EFFECT.get()) {
            return;
        }
        var g = event.getGuiGraphics();
        for (var slot : event.getContainerScreen().getMenu().slots) {
            if (!slot.isActive() || !matches(slot.getItem())) {
                continue;
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x5528dafa);
            g.renderOutline(slot.x - 1, slot.y - 1, 18, 18, 0xff19dfff);
            g.pose().popPose();
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(Bapp.ID + ".locate." + key, args);
    }

    private static Component inventory(Minecraft mc) {
        var slots = mc.player.getInventory();
        for (int i = 0; i < slots.getContainerSize(); i++) {
            if (!matches(slots.getItem(i))) {
                continue;
            }
            if (i < 9) {
                return text("hotbar", i + 1);
            }
            if (i < 36) {
                return text("bag", i / 9, i % 9 + 1);
            }
            return text(i == 40 ? "offhand" : "armor");
        }
        return text("state.inventory");
    }

    static void renderHud(RenderGuiEvent.Post event) {
        var packet = current();
        var mc = Minecraft.getInstance();
        if (packet == null
                || mc.player == null
                || !Feedback.LOCATE_HUD.get()
                || mc.options.hideGui) {
            return;
        }
        boolean missing = packet.markers().isEmpty();
        var marker = missing ? null : packet.markers().getFirst();
        var item = missing ? null : Bapp.PLUSHIES.get(marker.role());
        Component title =
                item == null
                        ? Component.translatable(Bapp.ID + ".album.locate")
                        : item.get().getDescription();
        Component state = text("state." + packet.state());
        Component detail = null;
        boolean own = packet.state().equals("inventory") || packet.state().equals("found");
        if (own) {
            detail = inventory(mc);
        } else if (marker != null) {
            var p = marker.pos();
            long distance = Math.round(Math.sqrt(p.distToCenterSqr(mc.player.position())));
            detail =
                    Component.literal(
                            "X " + p.getX() + "  Y " + p.getY() + "  Z " + p.getZ() + "   ·   "
                                    + distance + " m");
            if (packet.markers().size() > 1) {
                state = state.copy().append("  ×" + packet.markers().size());
            }
        }
        GuiGraphics g = event.getGuiGraphics();
        int x = 10,
                y = 10,
                w =
                        Math.min(
                                g.guiWidth() - 20,
                                Math.max(
                                        154,
                                        20
                                                + Math.max(
                                                        mc.font.width(title),
                                                        Math.max(
                                                                mc.font.width(state),
                                                                detail == null
                                                                        ? 0
                                                                        : mc.font.width(detail))))),
                h = detail == null ? 35 : 48;
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x50304760);
        g.fill(x, y, x + w, y + h, 0xf5f5fbff);
        g.fill(x, y, x + 3, y + h, 0xff28b9c3);
        g.drawString(mc.font, title, x + 10, y + 6, 0xff173958, false);
        g.drawString(mc.font, state, x + 10, y + 19, 0xff156292, false);
        if (detail != null) {
            g.drawString(mc.font, detail, x + 10, y + 32, 0xff173958, false);
        }
    }
}
