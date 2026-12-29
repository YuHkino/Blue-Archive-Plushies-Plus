package dev.bapp;

import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.AABB;

/** A short-lived snapshot for the requester, never an entity tracker. */
public final class LocationHint {
    private static java.util.UUID selected;
    private static long expires;
    static void select(java.util.UUID id) {
        selected=id;
        current=null;
        expires=net.minecraft.Util.getMillis()+60000;
    }
    public static boolean active(net.minecraft.world.inventory.Slot slot) {
        if(selected==null) return false;
        if(net.minecraft.Util.getMillis()>=expires) { selected=null; return false; }
        return slot.getItem().getItem() instanceof PlushItem && selected.equals(FabricPartners.id(slot.getItem()));
    }
    private static Marker current;
    private static long until;
    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Marker.TYPE,(packet,ctx)->{
            current=packet;
            until=net.minecraft.Util.getMillis()+10000;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->{current=null;selected=null;});
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
            if(current==null) return;
            if(!ctx.world().dimension().location().equals(current.dimension()) || net.minecraft.Util.getMillis()>=until) {
                current=null;
                return;
            }
            var eye=ctx.camera().getPosition();
            if(ctx.consumers()==null || ctx.matrixStack()==null || !current.pos().closerToCenterThan(eye,80)) return;
            LevelRenderer.renderLineBox(ctx.matrixStack(),ctx.consumers().getBuffer(RenderType.lines()),
                    new AABB(current.pos()).inflate(.035).move(-eye.x,-eye.y,-eye.z),.12f,.88f,1f,1f);
        });
    }
}
