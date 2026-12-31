package dev.bapp;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client hold intent. The server owns the clock, rejects other holders, and cues one voice per
 * press.
 */
public record PressPacket(BlockPos pos, boolean holding, boolean fresh)
        implements CustomPacketPayload {
    private static final Type<PressPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "press"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PressPacket> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    PressPacket::pos,
                    ByteBufCodecs.BOOL,
                    PressPacket::holding,
                    ByteBufCodecs.BOOL,
                    PressPacket::fresh,
                    PressPacket::new);

    @Override
    public Type<PressPacket> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, PressPacket::receive);
    }

    public static void send(BlockPos pos, boolean holding, boolean fresh) {
        PacketDistributor.sendToServer(new PressPacket(pos, holding, fresh));
    }

    private static void receive(PressPacket packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)
                || !player.canInteractWithBlock(packet.pos(), 2.0)) {
            return;
        }
        ServerLevel world = player.serverLevel();
        if (!(world.getBlockEntity(packet.pos()) instanceof PlushEntity plush)) {
            return;
        }
        long now = world.getGameTime();
        if (!packet.holding()) {
            plush.stopPress(player, now);
        } else if (packet.fresh()) {
            if (player.isSpectator()
                    || player.isShiftKeyDown()
                    || !player.getMainHandItem().isEmpty()) {
                return;
            }
            if (plush.startPress(player, now)) {
                Cue.send(player, plush.getBlockState().getBlock().asItem(), "chat");
            }
        } else {
            plush.keepPress(player, now);
        }
    }
}
