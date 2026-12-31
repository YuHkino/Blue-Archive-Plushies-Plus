package dev.bapp;

import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.renderer.*;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.AABB;

/** Follow confirmed entities only while the server renews the short lease. */
public final class LocationHint {
    private static UUID selected;
    private static long expires;

    static void select(UUID id) {
        selected = id;
        current = null;
        expires = Util.getMillis() + 60000;
    }

    public static boolean active(Slot slot) {
        if (selected == null) {
            return false;
        }
        if (Util.getMillis() >= expires) {
            selected = null;
            return false;
        }
        return slot.getItem().getItem() instanceof PlushItem
                && selected.equals(FabricPartners.id(slot.getItem()));
    }

    private static Marker current;
    private static long until;

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(
                Marker.TYPE,
                (packet, ctx) -> {
                    if (!packet.serial().equals(selected)) {
                        select(packet.serial());
                    }
                    current = packet.targets().isEmpty() ? null : packet;
                    until = Util.getMillis() + 3000;
                });
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> {
                    current = null;
                    selected = null;
                });
        WorldRenderEvents.AFTER_ENTITIES.register(
                ctx -> {
                    if (current == null) {
                        return;
                    }
                    if (!ctx.world().dimension().location().equals(current.dimension())
                            || Util.getMillis() >= until) {
                        current = null;
                        return;
                    }
                    var eye = ctx.camera().getPosition();
                    if (ctx.consumers() == null || ctx.matrixStack() == null) {
                        return;
                    }
                    for (var point : current.targets()) {
                        var entity =
                                point.entity() < 0 ? null : ctx.world().getEntity(point.entity());
                        var box = entity == null ? new AABB(point.pos()) : entity.getBoundingBox();
                        if (box.getCenter().distanceToSqr(eye) > 80 * 80) {
                            continue;
                        }
                        LevelRenderer.renderLineBox(
                                ctx.matrixStack(),
                                ctx.consumers().getBuffer(RenderType.lines()),
                                box.inflate(.055).move(-eye.x, -eye.y, -eye.z),
                                .12f,
                                .88f,
                                1f,
                                1f);
                    }
                });
    }
}
