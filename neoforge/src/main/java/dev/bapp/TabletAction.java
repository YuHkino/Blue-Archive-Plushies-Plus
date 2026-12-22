package dev.bapp;

import java.util.*;
import dev.bapp.HandbookItem.Progress.Reply;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client supplies intent only. Inventory, recipient and tickets are checked on the server. */
public record TabletAction(String action,String ticket,String target,String message,int color) implements CustomPacketPayload {
    private static final Type<TabletAction> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"tablet"));
    private static final StreamCodec<RegistryFriendlyByteBuf,TabletAction> CODEC=StreamCodec.composite(
        ByteBufCodecs.stringUtf8(12),TabletAction::action,ByteBufCodecs.stringUtf8(36),TabletAction::ticket,
        ByteBufCodecs.stringUtf8(16),TabletAction::target,ByteBufCodecs.stringUtf8(80),TabletAction::message,
        ByteBufCodecs.VAR_INT,TabletAction::color,TabletAction::new);
    private static final Map<ServerPlayer,Integer> last=new WeakHashMap<>();
    public Type<TabletAction> type() { return TYPE; }
    public void submit() { PacketDistributor.sendToServer(this); }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("5").playToServer(TYPE,CODEC,(a,ctx)->{
            if(ctx.player() instanceof ServerPlayer p) a.apply(p);
        });
    }
    private void apply(ServerPlayer p) {
        if(!p.isAlive() || p.isSpectator() || !p.isHolding(Bapp.HANDBOOK.get())
                || p.tickCount-last.getOrDefault(p,-10)<5) return;
        last.put(p,p.tickCount);
        if(action.equals("partners") || action.equals("mail")) {
            PacketDistributor.sendToPlayer(p,HandbookItem.Progress.snapshot(p,
                    action.equals("partners")?Reply.PARTNERS:Reply.MAIL,color));
            return;
        }
        var desk=ServiceDesk.of(p);
        boolean ok;
        if(action.equals("send")) {
            var to=p.getServer().getPlayerList().getPlayerByName(target);
            ok=to!=null && desk.send(p,to,message,color,ticket);
        } else ok=action.equals("refresh") || desk.handle(p,ticket,action);
        var reply=action.equals("refresh") ? Reply.REFRESH : ok ? Reply.DONE : Reply.FAILED;
        PacketDistributor.sendToPlayer(p,HandbookItem.Progress.snapshot(p,reply));
    }
}
