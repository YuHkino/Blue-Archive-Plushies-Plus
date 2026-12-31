package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Only the interacting player needs the cue. Audio and volume are client choices. */
public record Cue(String doll, String action) implements CustomPacketPayload {
    private static final Type<Cue> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "cue"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH),
                    Cue::doll,
                    ByteBufCodecs.stringUtf8(32),
                    Cue::action,
                    Cue::new);
    public static Consumer<Cue> receive = ignored -> {};

    public Type<Cue> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("2").playToClient(TYPE, CODEC, (cue, ctx) -> receive.accept(cue));
    }

    public static void send(LivingEntity player, Item item, String action) {
        if (player instanceof ServerPlayer server && server.connection != null) {
            PacketDistributor.sendToPlayer(
                    server, new Cue(BuiltInRegistries.ITEM.getKey(item).getPath(), action));
        }
    }
}
