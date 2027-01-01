package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** A single client-bound cue per rescue. The client owns density and appearance. */
record PlushBurst(int entity, int rgb) {
    private static final int RADIUS = 32;
    private static final SimpleChannel CHANNEL =
            ChannelBuilder.named(Bapp.id("rescue_burst")).networkProtocolVersion(1).simpleChannel();
    static Consumer<PlushBurst> receive;

    static void register() {
        CHANNEL.messageBuilder(PlushBurst.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(
                        (msg, buf) -> {
                            buf.writeVarInt(msg.entity);
                            buf.writeInt(msg.rgb);
                        })
                .decoder(buf -> new PlushBurst(buf.readVarInt(), buf.readInt()))
                .consumerMainThread((msg, context) -> receive.accept(msg))
                .add();
    }

    static void send(Player player, int color) {
        if (!(player instanceof ServerPlayer owner) || owner.connection == null) return;
        var burst = new PlushBurst(owner.getId(), color);
        for (var viewer : owner.serverLevel().players()) {
            if (viewer.connection != null && viewer.distanceToSqr(owner) <= RADIUS * RADIUS) {
                CHANNEL.send(burst, PacketDistributor.PLAYER.with(viewer));
            }
        }
    }
}
