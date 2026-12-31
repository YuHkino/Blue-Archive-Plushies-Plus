package dev.bapp;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

record BondNotice(String role, int value, boolean anniversary) implements CustomPacketPayload {
    static final Type<BondNotice> TYPE = new Type<>(Bapp.id("bond_notice"));
    static final StreamCodec<RegistryFriendlyByteBuf, BondNotice> CODEC =
            StreamCodec.of(
                    (b, n) -> {
                        b.writeUtf(n.role, Bapp.MAX_ID_LENGTH);
                        b.writeVarInt(n.value);
                        b.writeBoolean(n.anniversary);
                    },
                    b ->
                            new BondNotice(
                                    b.readUtf(Bapp.MAX_ID_LENGTH),
                                    b.readVarInt(),
                                    b.readBoolean()));

    @Override
    public Type<BondNotice> type() {
        return TYPE;
    }

    static void send(Player player, ItemStack item, int value, boolean anniversary) {
        if (player instanceof ServerPlayer p
                && p.connection != null
                && ServerPlayNetworking.canSend(p, TYPE)) {
            ServerPlayNetworking.send(
                    p, new BondNotice(FabricPartners.role(item), value, anniversary));
        } else {
            player.displayClientMessage(
                    anniversary
                            ? PartnerCommands.text("album.anniversary", value)
                            : PartnerCommands.text("album.rank" + value),
                    true);
        }
    }
}
