package dev.bapp;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Same validated server snapshot as the menu, sent only to clients with a viewer receiver. */
record Prices(SewingCosts.Book book) implements CustomPacketPayload {
    static final Type<Prices> TYPE = new Type<>(Bapp.id("viewer_prices"));
    static final StreamCodec<RegistryFriendlyByteBuf, Prices> CODEC =
            StreamCodec.of(
                    (b, p) -> {
                        b.writeBoolean(p.book != null);
                        if (p.book != null) {
                            SewingMenu.CODEC.encode(b, p.book);
                        }
                    },
                    b -> new Prices(b.readBoolean() ? SewingMenu.CODEC.decode(b) : null));

    public Type<Prices> type() {
        return TYPE;
    }

    static void send(ServerPlayer p, SewingCosts.Book prices) {
        if (ServerPlayNetworking.canSend(p, TYPE)) {
            ServerPlayNetworking.send(p, new Prices(prices));
        }
    }

    static SewingCosts.Book current;
    static Runnable refresh = () -> {};

    static void update(SewingCosts.Book book) {
        current = book;
        refresh.run();
    }
}
