package dev.bapp;

import dev.bapp.SewingCosts.*;
import java.io.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Each open menu binds the server snapshot it opened against. No client-supplied prices. */
public record CostSync(long revision, Book book) implements CustomPacketPayload {
    private static final ResourceLocation FILE =
            ResourceLocation.fromNamespaceAndPath(Bapp.ID, "sewing.json");
    private static final Type<CostSync> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "sewing_costs"));
    private static CostSync server;
    private static volatile CostSync client;
    public static Runnable refreshViewer = () -> {};

    public Type<CostSync> type() {
        return TYPE;
    }

    public static Book defaults() {
        try {
            return SewingCosts.read(new StringReader(SewingCosts.DEFAULT));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Book clientBook() {
        return client == null ? defaults() : client.book;
    }

    public static void disconnect() {
        client = null;
    }

    static CostSync current() {
        if (server == null) {
            server = new CostSync(0, defaults());
        }
        return server;
    }

    public static void start(ServerAboutToStartEvent event) {
        server = null;
        reload(event.getServer().getResourceManager());
    }

    public static void stop(ServerStoppedEvent event) {
        server = null;
    }

    private static void reload(ResourceProvider resources) {
        try {
            var file = resources.getResource(FILE);
            Book next = file.isPresent() ? SewingCosts.read(file.get().openAsReader()) : defaults();
            var candidate = new CostSync(server == null ? 1 : server.revision + 1, next);
            // Bound the resolved snapshot before publishing it.
            int entries = 0;
            for (var cost : next.overrides().values()) {
                entries += cost.first().options().size() + cost.second().options().size();
            }
            if (entries > 100000 || next.overrides().size() > Bapp.MAX_DESIGNS) {
                throw new IllegalArgumentException("Sewing override payload too large");
            }
            server = candidate;
        } catch (Exception e) {
            if (server == null) {
                throw new IllegalStateException("Invalid " + FILE, e);
            }
            com.mojang.logging.LogUtils.getLogger()
                    .error("Invalid {}; keeping sewing revision {}", FILE, server.revision, e);
        }
    }

    public static void sync(OnDatapackSyncEvent event) {
        boolean reloading = event.getPlayer() == null;
        if (reloading) {
            reload(event.getPlayerList().getServer().getResourceManager());
        }
        var snapshot = current();
        event.getRelevantPlayers()
                .forEach(
                        p -> {
                            if (reloading
                                    && p.containerMenu instanceof SewingMenu menu
                                    && !menu.currentPrices()) {
                                p.closeContainer();
                            }
                            // Fake players and server-side actors have no negotiated client
                            // channels.
                            if (p.connection != null
                                    && NetworkRegistry.hasChannel(p.connection, TYPE.id())) {
                                PacketDistributor.sendToPlayer(p, snapshot);
                            }
                        });
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, CostSync> CODEC =
            StreamCodec.of(
                    (b, data) -> {
                        b.writeVarLong(data.revision);
                        SewingWire.write(b, data.book);
                    },
                    b -> new CostSync(b.readVarLong(), SewingWire.read(b)));

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(
                        TYPE,
                        CODEC,
                        (data, ctx) -> {
                            client = data;
                            refreshViewer.run();
                        });
    }
}
