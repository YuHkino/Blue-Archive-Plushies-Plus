package dev.bapp;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** One visual event per rescue. No particle traffic for music or presses. */
record RescueBurst(int entity, int rgb) implements CustomPacketPayload {
    static final Type<RescueBurst> TYPE = new Type<>(Bapp.id("rescue_burst"));
    static final StreamCodec<RegistryFriendlyByteBuf, RescueBurst> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    RescueBurst::entity,
                    ByteBufCodecs.INT,
                    RescueBurst::rgb,
                    RescueBurst::new);

    public Type<RescueBurst> type() {
        return TYPE;
    }

    static void send(Player player, int color) {
        if (!(player instanceof ServerPlayer owner) || owner.connection == null) {
            return;
        }
        var event = new RescueBurst(owner.getId(), color);
        event.notifyPlayer(owner);
        for (var viewer : PlayerLookup.tracking(owner)) {
            if (viewer != owner && viewer.distanceToSqr(owner) <= 32 * 32) {
                event.notifyPlayer(viewer);
            }
        }
    }

    private void notifyPlayer(ServerPlayer viewer) {
        if (ServerPlayNetworking.canSend(viewer, TYPE)) {
            ServerPlayNetworking.send(viewer, this);
        }
    }
}
