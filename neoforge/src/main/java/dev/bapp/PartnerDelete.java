package dev.bapp;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server-authoritative, expiring confirmation for partner record removal. */
public record PartnerDelete(String action, String serial, String ticket, int request)
        implements CustomPacketPayload {
    private static final Type<PartnerDelete> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "partner_delete"));
    private static final Type<PartnerDelete> REPLY_TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "partner_delete_reply"));
    static final StreamCodec<RegistryFriendlyByteBuf, PartnerDelete> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(24),
                    PartnerDelete::action,
                    ByteBufCodecs.stringUtf8(36),
                    PartnerDelete::serial,
                    ByteBufCodecs.stringUtf8(36),
                    PartnerDelete::ticket,
                    ByteBufCodecs.VAR_INT,
                    PartnerDelete::request,
                    PartnerDelete::new);
    private static final Map<ServerPlayer, Challenge> PENDING = new WeakHashMap<>();
    public static Consumer<PartnerDelete> receive = ignored -> {};

    private record Challenge(UUID serial, String ticket, long expires, ItemStack original) {}

    public TabletRequests.Management intent() {
        return new TabletRequests.Management(action, serial, ticket, request);
    }

    public record Waiting(PartnerDelete sent, long started) {
        private TabletRequests.Waiting state() {
            return new TabletRequests.Waiting(sent.intent(), started);
        }

        public boolean expired(long now) {
            return state().expired(now);
        }

        public boolean accepts(PartnerDelete response) {
            return state().accepts(response.intent());
        }
    }

    @Override
    public Type<PartnerDelete> type() {
        return switch (action) {
            case "ticket",
                    "erased",
                    "released",
                    "failed",
                    "adopted",
                    "adopt_failed",
                    "starred",
                    "unstarred" ->
                    REPLY_TYPE;
            default -> TYPE;
        };
    }

    public void submit() {
        PacketDistributor.sendToServer(this);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("10")
                .playToServer(
                        TYPE,
                        CODEC,
                        (packet, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                handle(player, packet);
                            }
                        });
        event.registrar("10")
                .playToClient(REPLY_TYPE, CODEC, (packet, context) -> receive.accept(packet));
    }

    private void reply(ServerPlayer player, String result, String token) {
        PacketDistributor.sendToPlayer(player, new PartnerDelete(result, serial, token, request));
    }

    private void refuse(ServerPlayer player) {
        reply(player, "adopt".equals(action) ? "adopt_failed" : "failed", "");
    }

    private static boolean allowed(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.isHolding(Bapp.TABLET.get());
    }

    private static void handle(ServerPlayer player, PartnerDelete packet) {
        if (!allowed(player)) {
            packet.refuse(player);
            return;
        }
        try {
            if ("adopt".equals(packet.action()) && packet.serial().startsWith("+")) {
                packet.reply(
                        player,
                        Registration.confirm(player, packet.serial()) ? "adopted" : "adopt_failed",
                        "");
                return;
            }
            UUID serial = UUID.fromString(packet.serial());
            switch (packet.action()) {
                case "erase" ->
                        packet.reply(
                                player,
                                Companions.erasePersonal(player, serial) ? "erased" : "failed",
                                "");
                case "prepare" -> {
                    if (!Companions.releasable(player, serial)) {
                        packet.reply(player, "failed", "");
                        return;
                    }
                    String ticket = UUID.randomUUID().toString();
                    PENDING.put(
                            player,
                            new Challenge(
                                    serial,
                                    ticket,
                                    player.level().getGameTime() + 200,
                                    player.getOffhandItem().copy()));
                    packet.reply(player, "ticket", ticket);
                }
                case "confirm" -> {
                    Challenge c = PENDING.remove(player);
                    if (c == null
                            || !c.serial.equals(serial)
                            || !c.ticket.equals(packet.ticket())
                            || player.level().getGameTime() >= c.expires
                            || !ItemStack.matches(c.original, player.getOffhandItem())) {
                        packet.reply(player, "failed", "");
                        return;
                    }
                    packet.reply(
                            player, Companions.release(player, serial) ? "released" : "failed", "");
                }
                case "adopt" -> {
                    var stack = player.getOffhandItem();
                    boolean valid =
                            stack.getCount() == 1
                                    && stack.getItem() instanceof PlushItem
                                    && serial.equals(Companions.id(stack))
                                    && ServiceDesk.permitted(player, stack);
                    packet.reply(
                            player,
                            valid && Companions.adopt(player, stack) ? "adopted" : "adopt_failed",
                            "");
                }
                case "star" -> {
                    boolean active = Companions.toggleStar(player, serial);
                    packet.reply(
                            player,
                            Companions.registered(player, serial)
                                    ? (active ? "starred" : "unstarred")
                                    : "failed",
                            "");
                }
                default -> packet.reply(player, "failed", "");
            }
        } catch (IllegalArgumentException ignored) {
            packet.refuse(player);
        }
    }
}
