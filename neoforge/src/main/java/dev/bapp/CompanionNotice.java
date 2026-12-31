package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Small, private-to-the-player notification for a bond level crossing. */
public record CompanionNotice(String role, int level) implements CustomPacketPayload {
    private static final Type<CompanionNotice> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "companion_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CompanionNotice> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH),
                    CompanionNotice::role,
                    ByteBufCodecs.VAR_INT,
                    CompanionNotice::level,
                    CompanionNotice::new);
    public static Consumer<CompanionNotice> receive = ignored -> {};

    @Override
    public Type<CompanionNotice> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (notice, context) -> receive.accept(notice));
    }

    public static void send(ServerPlayer player, String role, int level) {
        if (player.connection != null) {
            PacketDistributor.sendToPlayer(player, new CompanionNotice(role, level));
        }
    }
}
