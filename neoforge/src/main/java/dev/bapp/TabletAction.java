package dev.bapp;

import dev.bapp.TabletItem.Progress.Reply;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client supplies intent only. Inventory, recipient and tickets are checked on the server. */
public record TabletAction(
        String action, String ticket, String target, String message, int color, int request)
        implements CustomPacketPayload {
    private static final Type<TabletAction> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "tablet"));
    static final StreamCodec<RegistryFriendlyByteBuf, TabletAction> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(12),
                    TabletAction::action,
                    ByteBufCodecs.stringUtf8(36),
                    TabletAction::ticket,
                    ByteBufCodecs.stringUtf8(16),
                    TabletAction::target,
                    ByteBufCodecs.stringUtf8(80),
                    TabletAction::message,
                    ByteBufCodecs.VAR_INT,
                    TabletAction::color,
                    ByteBufCodecs.VAR_INT,
                    TabletAction::request,
                    TabletAction::new);
    private static final Map<ServerPlayer, Integer> last = new WeakHashMap<>();

    // The server keeps only the newest query between polls. Mail actions have a separate budget.
    private static final Map<ServerPlayer, PartnerQuery> pending = new WeakHashMap<>();
    private static final Map<ServerPlayer, TabletAction> mailPages = new WeakHashMap<>();

    public record PartnerQuery(
            String text,
            List<Integer> roles,
            int order,
            boolean carried,
            boolean sent,
            int page,
            int request)
            implements CustomPacketPayload {
        private static final Type<PartnerQuery> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "partner_query"));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Integer>> HINTS =
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Bapp.MAX_DESIGNS)).cast();
        public static final StreamCodec<RegistryFriendlyByteBuf, PartnerQuery> CODEC =
                StreamCodec.of(
                        (b, q) -> {
                            b.writeUtf(q.text, 48);
                            HINTS.encode(b, q.roles);
                            b.writeVarInt(q.order);
                            b.writeBoolean(q.carried);
                            b.writeBoolean(q.sent);
                            b.writeVarInt(q.page);
                            b.writeVarInt(q.request);
                        },
                        b ->
                                new PartnerQuery(
                                        b.readUtf(48),
                                        HINTS.decode(b),
                                        b.readVarInt(),
                                        b.readBoolean(),
                                        b.readBoolean(),
                                        b.readVarInt(),
                                        b.readVarInt()));

        @Override
        public Type<PartnerQuery> type() {
            return TYPE;
        }

        public void submit() {
            PacketDistributor.sendToServer(this);
        }

        private void apply(ServerPlayer player) {
            if (!canRead(player)) {
                return;
            }
            var ids = List.copyOf(Bapp.PLUSHIES.keySet());
            var safeRoles =
                    roles.stream()
                            .filter(i -> i >= 0 && i < ids.size())
                            .map(ids::get)
                            .collect(Collectors.toSet());
            var orders = Companions.Order.values();
            var query =
                    new Companions.Query(
                            StringUtil.filterText(text),
                            safeRoles,
                            orders[Math.floorMod(order, orders.length)],
                            carried,
                            sent);
            PacketDistributor.sendToPlayer(
                    player, TabletItem.Progress.partners(player, page, query, request));
        }
    }

    private static boolean canRead(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.isHolding(Bapp.TABLET.get());
    }

    static void poll(ServerPlayer p) {
        if (p.tickCount % 5 != 0 || pending.isEmpty() && mailPages.isEmpty()) {
            return;
        }
        var query = pending.remove(p);
        var mail = mailPages.remove(p);
        if (!canRead(p)) {
            return;
        }
        if (query != null) {
            query.apply(p);
        }
        if (mail != null) {
            mail.reply(p, Reply.MAIL, mail.color);
        }
    }

    private static boolean allowed(ServerPlayer p) {
        if (!canRead(p) || p.tickCount - last.getOrDefault(p, -10) < 5) {
            return false;
        }
        last.put(p, p.tickCount);
        return true;
    }

    public Type<TabletAction> type() {
        return TYPE;
    }

    public void submit() {
        PacketDistributor.sendToServer(this);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(RoleLifecycle.protocol())
                .playToServer(
                        TYPE,
                        CODEC,
                        (a, ctx) -> {
                            if (ctx.player() instanceof ServerPlayer p) {
                                a.apply(p);
                            }
                        });
        event.registrar(RoleLifecycle.protocol())
                .playToServer(
                        PartnerQuery.TYPE,
                        PartnerQuery.CODEC,
                        (query, ctx) -> {
                            if (ctx.player() instanceof ServerPlayer p && canRead(p)) {
                                pending.put(p, query);
                            }
                        });
    }

    private void reply(ServerPlayer p, Reply type, int page) {
        PacketDistributor.sendToPlayer(
                p, TabletItem.Progress.snapshot(p, type, page).correlated(request));
    }

    public boolean expects(Reply type, int sequence) {
        return new TabletRequests.Mail(action, ticket, target, message, color, request)
                .expects(TabletView.Reply.valueOf(type.name()), sequence);
    }

    private void apply(ServerPlayer p) {
        if (!canRead(p) || request == 0) {
            return;
        }
        if (action.equals("mail")) {
            mailPages.put(p, this);
            return;
        }
        if (!Set.of("refresh", "send", "claim", "decline").contains(action)) {
            return;
        }
        mailPages.remove(p);
        if (!allowed(p)) {
            PacketDistributor.sendToPlayer(
                    p,
                    new TabletItem.Progress(
                            List.of(),
                            List.of(),
                            List.of(),
                            List.of(),
                            "",
                            new TabletItem.Cursor(Reply.BUSY, 0, 0, 0, 0, request)));
            return;
        }
        var desk = ServiceDesk.of(p);
        boolean ok;
        if (action.equals("send")) {
            var to = p.getServer().getPlayerList().getPlayerByName(target);
            ok = to != null && desk.send(p, to, message, color, ticket);
        } else {
            ok = action.equals("refresh") || desk.handle(p, ticket, action);
        }
        var reply = action.equals("refresh") ? Reply.REFRESH : ok ? Reply.DONE : Reply.FAILED;
        reply(p, reply, 0);
    }
}
