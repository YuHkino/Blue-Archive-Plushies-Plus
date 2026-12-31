package dev.bapp;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Vanilla interaction starts a press. Packets can only refresh or release an existing hold. */
record PressIntent(BlockPos pos, boolean held) implements CustomPacketPayload {
    static final Type<PressIntent> TYPE = new Type<>(Bapp.id("press"));
    static final StreamCodec<RegistryFriendlyByteBuf, PressIntent> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    PressIntent::pos,
                    ByteBufCodecs.BOOL,
                    PressIntent::held,
                    PressIntent::new);

    public Type<PressIntent> type() {
        return TYPE;
    }

    static void init() {
        PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                TYPE,
                (msg, ctx) -> {
                    var p = ctx.player();
                    var level = p.serverLevel();
                    if (!level.hasChunkAt(msg.pos)
                            || !p.canInteractWithBlock(msg.pos, 0)
                            || !(level.getBlockEntity(msg.pos) instanceof PlushEntity doll)) return;
                    boolean hold =
                            msg.held
                                    && p.isAlive()
                                    && !p.isSpectator()
                                    && !p.isShiftKeyDown()
                                    && !p.isUsingItem()
                                    && p.getMainHandItem().isEmpty()
                                    && p.pick(p.blockInteractionRange(), 1, false)
                                            instanceof net.minecraft.world.phys.BlockHitResult hit
                                    && hit.getType()
                                            == net.minecraft.world.phys.HitResult.Type.BLOCK
                                    && hit.getBlockPos().equals(msg.pos);
                    doll.refresh(p.getUUID(), hold, level.getGameTime());
                });
    }
}
