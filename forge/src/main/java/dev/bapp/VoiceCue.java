package dev.bapp;

import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** Server only signals a scene to its actor. Clips, language and gain stay local. */
public record VoiceCue(String role, String scene) {
    static final StreamCodec<FriendlyByteBuf, VoiceCue> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH),
                    VoiceCue::role,
                    ByteBufCodecs.stringUtf8(32),
                    VoiceCue::scene,
                    VoiceCue::new);
    private static final SimpleChannel CHANNEL =
            ChannelBuilder.named(Bapp.id("voice_cue")).networkProtocolVersion(1).simpleChannel();
    public static Consumer<VoiceCue> receiver;

    static void register() {
        CHANNEL.messageBuilder(VoiceCue.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> CODEC.encode(buf, msg))
                .decoder(CODEC::decode)
                .consumerMainThread((msg, ctx) -> receiver.accept(msg))
                .add();
    }

    static void send(LivingEntity actor, ItemStack stack, String scene) {
        if (actor instanceof ServerPlayer player
                && player.connection != null
                && !player.hasDisconnected()
                && stack.getItem() instanceof PlushItem) {
            CHANNEL.send(
                    new VoiceCue(Bapp.role(stack), scene), PacketDistributor.PLAYER.with(player));
        }
    }
}
