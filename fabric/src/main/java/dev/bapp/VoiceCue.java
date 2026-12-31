package dev.bapp;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Only the interacting player receives a role and scene. The client selects the local audio. */
public record VoiceCue(String role, String scene) implements CustomPacketPayload {
    public static final Type<VoiceCue> TYPE = new Type<>(Bapp.id("voice_cue"));
    static final StreamCodec<RegistryFriendlyByteBuf, VoiceCue> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH),
                    VoiceCue::role,
                    ByteBufCodecs.stringUtf8(32),
                    VoiceCue::scene,
                    VoiceCue::new);

    public Type<VoiceCue> type() {
        return TYPE;
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
    }

    static void send(LivingEntity actor, ItemStack stack, String scene) {
        if (actor instanceof ServerPlayer p
                && p.connection != null
                && ServerPlayNetworking.canSend(p, TYPE)) {
            ServerPlayNetworking.send(p, new VoiceCue(FabricPartners.role(stack), scene));
        }
    }
}
