package dev.bapp;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server-authoritative, expiring confirmation for partner record removal. */
public record PartnerDelete(String action,String serial,String ticket) implements CustomPacketPayload {
    private static final Type<PartnerDelete> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"partner_delete"));
    private static final Type<PartnerDelete> REPLY_TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"partner_delete_reply"));
    private static final StreamCodec<RegistryFriendlyByteBuf,PartnerDelete> CODEC=StreamCodec.composite(
            ByteBufCodecs.stringUtf8(24),PartnerDelete::action,
            ByteBufCodecs.stringUtf8(36),PartnerDelete::serial,
            ByteBufCodecs.stringUtf8(36),PartnerDelete::ticket,PartnerDelete::new);
    private static final Map<ServerPlayer,Challenge> PENDING=new WeakHashMap<>();
    public static Consumer<PartnerDelete> receive=ignored->{};
    private record Challenge(UUID serial,String ticket,long expires) {}
    @Override public Type<PartnerDelete> type() {
        return switch(action) {
            case "ticket","erased","retired","failed","adopted","adopt_failed","starred","unstarred","chiefed","unchiefed" -> REPLY_TYPE;
            default -> TYPE;
        };
    }
    public void submit() { PacketDistributor.sendToServer(this); }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("8").playToServer(TYPE,CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer player) handle(player,packet);
        });
        event.registrar("8").playToClient(REPLY_TYPE,CODEC,(packet,context)->receive.accept(packet));
    }
    private static void send(ServerPlayer player,String action,String serial,String ticket) {
        PacketDistributor.sendToPlayer(player,new PartnerDelete(action,serial,ticket));
    }
    private static boolean allowed(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.isHolding(Bapp.HANDBOOK.get());
    }
    private static void handle(ServerPlayer player,PartnerDelete packet) {
        if(!allowed(player)) return;
        try {
            if("adopt".equals(packet.action()) && packet.serial().startsWith("+")) {
                send(player,Registration.confirm(player,packet.serial())?"adopted":"adopt_failed",packet.serial(),"");
                return;
            }
            UUID serial=UUID.fromString(packet.serial());
            switch(packet.action()) {
                case "erase" -> send(player,Companions.erasePersonal(player,serial)?"erased":"failed",packet.serial(),"");
                case "prepare" -> {
                    if(!CompanionRegistry.canRetire(player,serial)) {
                        send(player,"failed",packet.serial(),""); return;
                    }
                    String ticket=UUID.randomUUID().toString();
                    PENDING.put(player,new Challenge(serial,ticket,player.level().getGameTime()+200));
                    send(player,"ticket",packet.serial(),ticket);
                }
                case "confirm" -> {
                    Challenge c=PENDING.remove(player);
                    if(c==null || !c.serial.equals(serial) || !c.ticket.equals(packet.ticket())
                            || player.level().getGameTime()>c.expires) {
                        send(player,"failed",packet.serial(),""); return;
                    }
                    send(player,Companions.retire(player,serial)?"retired":"failed",packet.serial(),"");
                }
                case "adopt" -> {
                    var stack=player.getOffhandItem();
                    boolean valid=stack.getCount()==1 && stack.getItem() instanceof PlushItem
                            && serial.equals(Companions.id(stack))
                            && !Companions.retired(player,serial) && ServiceDesk.permitted(player,stack);
                    send(player,valid && Companions.adopt(player,stack)?"adopted":"adopt_failed",packet.serial(),"");
                }
                case "star" -> {
                    boolean active=Companions.toggleStar(player,serial);
                    send(player,Companions.registered(player,serial)?(active?"starred":"unstarred"):"failed",packet.serial(),"");
                }
                case "chief" -> {
                    // Compatibility with pre-merge clients. Chief now toggles the same star flag.
                    boolean active=Companions.toggleStar(player,serial);
                    send(player,Companions.registered(player,serial)?(active?"starred":"unstarred"):"failed",packet.serial(),"");
                }
                default -> send(player,"failed",packet.serial(),"");
            }
        } catch(IllegalArgumentException ignored) { send(player,"failed","",""); }
    }
}
