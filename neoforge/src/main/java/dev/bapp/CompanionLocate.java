package dev.bapp;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** On-demand, server-bounded locator for one owned companion UUID. */
public record CompanionLocate(
        boolean reply, String serial, String state, String world, List<Marker> markers)
        implements CustomPacketPayload {
    private static final Type<CompanionLocate> REQUEST =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "locate"));
    private static final Type<CompanionLocate> RESPONSE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "locate_reply"));
    public static final int PLACED = 0, DROP = 1, CONTAINER = 2, HELD = 3, FRAME = 4, MOB = 5;
    private static final long DURATION = 60 * 20;

    public record Marker(int kind, int entityId, BlockPos pos, String role) {
        static void write(RegistryFriendlyByteBuf b, Marker m) {
            b.writeByte(m.kind);
            b.writeVarInt(m.entityId);
            b.writeBlockPos(m.pos);
            b.writeUtf(m.role, Bapp.MAX_ID_LENGTH);
        }

        static Marker read(RegistryFriendlyByteBuf b) {
            return new Marker(
                    b.readByte(), b.readVarInt(), b.readBlockPos(), b.readUtf(Bapp.MAX_ID_LENGTH));
        }
    }

    public static Consumer<CompanionLocate> receive = ignored -> {};
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();

    static final class Session {
        final UUID serial;
        final String world;
        final long started;
        private long nextRefresh;
        private boolean searching;
        private final LocateScan scan = new LocateScan();

        Session(UUID serial, ServerLevel level) {
            this.serial = serial;
            world = level.dimension().location().toString();
            started = level.getGameTime();
        }

        boolean valid(ServerPlayer player, long now) {
            return now - started < DURATION
                    && player.isAlive()
                    && !player.isSpectator()
                    && world.equals(player.level().dimension().location().toString())
                    && CompanionRegistry.manages(player, serial);
        }

        CompanionLocate refresh(ServerPlayer player, long now) {
            nextRefresh = now + 10;
            var level = player.serverLevel();
            var ledger = CompanionLedger.get(level);
            String id = serial.toString();
            if (!valid(player, now)) {
                return new CompanionLocate(true, id, "clear", "", List.of());
            }
            if (ledger.safety.blocked(id)) {
                return new CompanionLocate(true, id, "conflict", world, List.of());
            }
            if (ledger.reserved(id)) {
                return new CompanionLocate(
                        true,
                        id,
                        ledger.returns.contains(id) ? "returning" : "desk",
                        world,
                        List.of());
            }
            var search = new CompanionSearch(level, serial);
            var own = search.find(player.getInventory());
            if (!own.isEmpty()) {
                return new CompanionLocate(
                        true,
                        id,
                        searching ? "found" : "inventory",
                        world,
                        List.of(
                                new Marker(
                                        HELD,
                                        player.getId(),
                                        player.blockPosition(),
                                        Companions.role(own))));
            }
            if (!search.find(player.getEnderChestInventory()).isEmpty()) {
                return new CompanionLocate(true, id, "ender", world, List.of());
            }
            if (!search.find(player.containerMenu.getCarried()).isEmpty()) {
                return new CompanionLocate(true, id, "cursor", world, List.of());
            }
            searching = true;
            var markers = scan.nearby(search, player, now);
            String state =
                    markers.isEmpty()
                            ? "missing"
                            : switch (markers.getFirst().kind) {
                                case PLACED -> "placed";
                                case DROP -> "drop";
                                case FRAME -> "frame";
                                case MOB -> "carrier";
                                case CONTAINER -> "container";
                                default -> "held";
                            };
            return new CompanionLocate(true, id, state, world, markers);
        }
    }

    public CompanionLocate(UUID serial) {
        this(false, serial.toString(), "", "", List.of());
    }

    static final StreamCodec<RegistryFriendlyByteBuf, CompanionLocate> CODEC =
            StreamCodec.of(
                    (b, p) -> {
                        b.writeBoolean(p.reply);
                        b.writeUtf(p.serial, 36);
                        b.writeUtf(p.state, 24);
                        b.writeUtf(p.world, 32767);
                        b.writeVarInt(Math.min(64, p.markers.size()));
                        p.markers.stream().limit(64).forEach(m -> Marker.write(b, m));
                    },
                    b -> {
                        boolean reply = b.readBoolean();
                        String serial = b.readUtf(36),
                                state = b.readUtf(24),
                                world = b.readUtf(32767);
                        int count = b.readVarInt();
                        if (count < 0 || count > 64) {
                            throw new IllegalArgumentException("Invalid locator marker count");
                        }
                        var markers = new ArrayList<Marker>(count);
                        for (int i = 0; i < count; i++) {
                            markers.add(Marker.read(b));
                        }
                        return new CompanionLocate(reply, serial, state, world, markers);
                    });

    @Override
    public Type<CompanionLocate> type() {
        return reply ? RESPONSE : REQUEST;
    }

    public void submit() {
        PacketDistributor.sendToServer(this);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("4")
                .playToServer(
                        REQUEST,
                        CODEC,
                        (packet, ctx) -> {
                            if (ctx.player() instanceof ServerPlayer player) {
                                start(player, packet.serial);
                            }
                        });
        event.registrar("4").playToClient(RESPONSE, CODEC, (packet, ctx) -> receive.accept(packet));
    }

    private static boolean allowed(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.isHolding(Bapp.TABLET.get());
    }

    static Session start(ServerPlayer player, String text) {
        if (!allowed(player)) {
            return null;
        }
        UUID serial;
        try {
            serial = UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!CompanionRegistry.manages(player, serial)) {
            return null;
        }
        Session old = SESSIONS.get(player);
        if (old != null && player.level().getGameTime() - old.started < 10) {
            return null;
        }
        Session session = new Session(serial, player.serverLevel());
        SESSIONS.put(player, session);
        return session;
    }

    public static void tick(ServerPlayer player) {
        var session = SESSIONS.get(player);
        if (session == null) {
            return;
        }
        long now = player.level().getGameTime();
        if (now < session.nextRefresh) {
            return;
        }
        if (!session.valid(player, now)) {
            SESSIONS.remove(player);
            PacketDistributor.sendToPlayer(
                    player,
                    new CompanionLocate(true, session.serial.toString(), "clear", "", List.of()));
            return;
        }
        var response = session.refresh(player, now);
        if (response.state.equals("found")) {
            SESSIONS.remove(player);
        }
        PacketDistributor.sendToPlayer(player, response);
    }
}
