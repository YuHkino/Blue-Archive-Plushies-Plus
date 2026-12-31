package dev.bapp;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * Only server-side use can start a press. A message may renew or end that player's existing press.
 */
record PlushPress(BlockPos pos, boolean held) {
    private static final SimpleChannel CHANNEL =
            ChannelBuilder.named(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "press"))
                    .networkProtocolVersion(1)
                    .simpleChannel();

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(PlushPress::allowPickup);
        CHANNEL.messageBuilder(PlushPress.class, NetworkDirection.PLAY_TO_SERVER)
                .encoder(
                        (msg, buf) -> {
                            buf.writeBlockPos(msg.pos);
                            buf.writeBoolean(msg.held);
                        })
                .decoder(buf -> new PlushPress(buf.readBlockPos(), buf.readBoolean()))
                .consumerMainThread(
                        (msg, context) -> {
                            var player = context.getSender();
                            if (player == null) {
                                return;
                            }
                            var level = player.serverLevel();
                            if (!level.hasChunkAt(msg.pos)
                                    || !player.canInteractWithBlock(msg.pos, 0)
                                    || !(level.getBlockEntity(msg.pos)
                                            instanceof PlushEntity doll)) {
                                return;
                            }
                            boolean valid =
                                    msg.held
                                            && player.isAlive()
                                            && !player.isSpectator()
                                            && !player.isShiftKeyDown()
                                            && !player.isUsingItem()
                                            && player.getMainHandItem().isEmpty()
                                            && player.pick(player.blockInteractionRange(), 1, false)
                                                    instanceof BlockHitResult hit
                                            && hit.getType() == HitResult.Type.BLOCK
                                            && hit.getBlockPos().equals(msg.pos);
                            doll.refresh(player.getUUID(), valid, level.getGameTime());
                        })
                .add();
    }

    // Sneaking with an occupied offhand normally bypasses block use.
    private static void allowPickup(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (event.getHand() == InteractionHand.MAIN_HAND
                && player.isShiftKeyDown()
                && player.getMainHandItem().isEmpty()
                && !player.getOffhandItem().isEmpty()
                && event.getUseBlock() == Event.Result.DEFAULT
                && event.getLevel().getBlockState(event.getPos()).getBlock()
                        instanceof PlushBlock) {
            event.setUseBlock(Event.Result.ALLOW);
        }
    }

    void send() {
        CHANNEL.send(this, PacketDistributor.SERVER.noArg());
    }
}
