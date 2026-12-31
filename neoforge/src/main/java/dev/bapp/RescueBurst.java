package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One message per rescue. Each observer can disable or reduce the effect locally. */
public record RescueBurst(int entity, int rgb) implements CustomPacketPayload {
    private static final Type<RescueBurst> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "rescue_burst"));
    private static final StreamCodec<RegistryFriendlyByteBuf, RescueBurst> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    RescueBurst::entity,
                    ByteBufCodecs.INT,
                    RescueBurst::rgb,
                    RescueBurst::new);
    public static Consumer<RescueBurst> receive = ignored -> {};

    public Type<RescueBurst> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, ctx) -> receive.accept(packet));
    }
}
