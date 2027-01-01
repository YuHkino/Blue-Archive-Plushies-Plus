package dev.bapp;

import java.util.BitSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** Clients send bounded intentions only. Each reply replaces the one-use session token. */
final class TabletNetwork {
    private static final int SESSION_TICKS = 10 * 60 * 20;
    private static final int CONFIRMATION_TICKS = 10 * 20;
    static final UUID NONE = new UUID(0, 0);

    enum Op {
        HOME,
        ROSTER,
        PARTNERS,
        ADOPT,
        LOCATE,
        MAIL,
        SEND,
        CLAIM,
        RETURN,
        RECALL,
        HISTORY,
        ERASE,
        RETIRE,
        STAR,
        PREPARE
    }

    record Request(
            UUID token,
            Op op,
            UUID id,
            int page,
            String name,
            String note,
            int color,
            BitSet roles) {
        Request(UUID token, Op op, UUID id, int page, String name, String note, int color) {
            this(token, op, id, page, name, note, color, new BitSet());
        }

        static final StreamCodec<FriendlyByteBuf, Request> CODEC =
                StreamCodec.of(
                        (b, r) -> {
                            b.writeUUID(r.token);
                            b.writeEnum(r.op);
                            b.writeUUID(r.id);
                            b.writeVarInt(r.page);
                            b.writeUtf(r.name, 128);
                            b.writeUtf(r.note, 80);
                            b.writeByte(r.color);
                            if (r.op == Op.PARTNERS
                                    || r.op == Op.LOCATE
                                    || r.op == Op.ERASE
                                    || r.op == Op.RETIRE
                                    || r.op == Op.ADOPT) {
                                b.writeByteArray(r.roles.toByteArray());
                            }
                        },
                        b -> {
                            var token = b.readUUID();
                            var op = b.readEnum(Op.class);
                            var request =
                                    new Request(
                                            token,
                                            op,
                                            b.readUUID(),
                                            b.readVarInt(),
                                            b.readUtf(128),
                                            b.readUtf(80),
                                            b.readUnsignedByte());
                            if (op == Op.PARTNERS
                                    || op == Op.LOCATE
                                    || op == Op.ERASE
                                    || op == Op.RETIRE
                                    || op == Op.ADOPT) {
                                request.roles.or(
                                        BitSet.valueOf(
                                                b.readByteArray((Bapp.MAX_DESIGNS + 7) / 8)));
                            }
                            return request;
                        });
    }

    record View(UUID token, boolean open, CompoundTag data) {
        static final StreamCodec<FriendlyByteBuf, View> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeUUID(v.token);
                            b.writeBoolean(v.open);
                            b.writeNbt(v.data);
                        },
                        b ->
                                new View(
                                        b.readUUID(),
                                        b.readBoolean(),
                                        Objects.requireNonNull(b.readNbt())));
    }

    private record Confirmation(UUID id, String ticket, long expires, ItemStack original) {}

    private record Session(UUID token, long expires, Confirmation confirmation) {}

    private static final Map<Player, Session> sessions = new WeakHashMap<>();

    private static final SimpleChannel CHANNEL =
            ChannelBuilder.named(Bapp.id("tablet")).networkProtocolVersion(2).simpleChannel();

    // Client listeners are installed only on a physical client.
    record PriceUpdate(byte[] bytes) {}

    static Consumer<byte[]> updatePrices;
    static Consumer<View> receive;
    static Consumer<TabletMarker> marker;

    static void init() {
        CHANNEL.messageBuilder(Request.class, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> Request.CODEC.encode(buf, msg))
                .decoder(Request.CODEC::decode)
                .consumerMainThread(
                        (request, context) -> {
                            var p = context.getSender();
                            if (p == null || p.connection == null || p.hasDisconnected()) return;
                            var reply = handle(p, request);
                            if (reply != null) send(p, reply);
                        })
                .add();
        CHANNEL.messageBuilder(PriceUpdate.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeByteArray(msg.bytes()))
                .decoder(buf -> new PriceUpdate(buf.readByteArray(SewingMenu.MAX_SNAPSHOT_BYTES)))
                .consumerMainThread((msg, ctx) -> updatePrices.accept(msg.bytes()))
                .add();
        CHANNEL.messageBuilder(View.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> View.CODEC.encode(buf, msg))
                .decoder(View.CODEC::decode)
                .consumerMainThread((msg, context) -> receive.accept(msg))
                .add();
        CHANNEL.messageBuilder(TabletMarker.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> TabletMarker.CODEC.encode(buf, msg))
                .decoder(TabletMarker.CODEC::decode)
                .consumerMainThread((msg, context) -> marker.accept(msg))
                .add();
        MinecraftForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedOutEvent event) -> sessions.remove(event.getEntity()));
        PartnerLocator.init();
    }

    static void send(Request request) {
        CHANNEL.send(request, PacketDistributor.SERVER.noArg());
    }

    static <T> void send(ServerPlayer p, T msg) {
        CHANNEL.send(msg, PacketDistributor.PLAYER.with(p));
    }

    static void open(ServerPlayer p) {
        if (!allowed(p)) {
            return;
        }
        if (p.getCooldowns().isOnCooldown(Bapp.TABLET.get())) {
            return;
        }
        p.getCooldowns().addCooldown(Bapp.TABLET.get(), 5);
        PartnerLife.award(p, "schale_tablet");
        send(p, start(p));
    }

    private static boolean allowed(Player p) {
        return p.isAlive()
                && !p.isSpectator()
                && p.isHolding(Bapp.TABLET.get())
                && p.containerMenu == p.inventoryMenu;
    }

    static View start(Player p) {
        return reply(p, true, new CompoundTag(), null);
    }

    static View handle(Player p, Request r) {
        var session = sessions.get(p);
        if (session == null
                || !session.token.equals(r.token)
                || !allowed(p)
                || p.level().getGameTime() > session.expires
                || r.page < 0
                || r.page > 1000000) {
            return null;
        }
        sessions.remove(p);
        var data = new CompoundTag();
        Confirmation challenge = null;
        switch (r.op) {
            case STAR -> {
                if (!TabletPages.star(p, r.id, data)) {
                    data.putString("action", "failed");
                }
            }
            case PREPARE -> {
                var stack = p.getOffhandItem();
                if (r.id.equals(Partners.id(stack)) && PartnerLife.owned(p, stack)) {
                    challenge =
                            new Confirmation(
                                    r.id,
                                    UUID.randomUUID().toString(),
                                    p.level().getGameTime() + CONFIRMATION_TICKS,
                                    stack.copy());
                    data.putString("action", "ticket");
                    data.putString("challenge", challenge.ticket);
                } else {
                    data.putString("action", "failed");
                }
            }
            case HOME, ROSTER -> {}
            case PARTNERS, ADOPT, LOCATE, ERASE, RETIRE -> {
                if (r.op == Op.ERASE || r.op == Op.RETIRE) {
                    boolean retire = r.op == Op.RETIRE;
                    var c = session.confirmation;
                    boolean verified =
                            !retire
                                    || c != null
                                            && c.id.equals(r.id)
                                            && c.ticket.equals(r.name)
                                            && p.level().getGameTime() <= c.expires
                                            && ItemStack.matches(c.original, p.getOffhandItem());
                    boolean ok = verified && Partners.manage(p, r.id, retire);
                    data.putString("action", ok ? (retire ? "released" : "erased") : "failed");
                    data.putString(
                            "result", ok ? (retire ? "retireDone" : "eraseDone") : "deleteFailed");
                }
                if (r.op == Op.ADOPT) {
                    boolean ok =
                            r.name.equals(Partners.role(p.getOffhandItem())) && Partners.adopt(p);
                    data.putString("action", ok ? "adopted" : "adopt_failed");
                    data.putString("result", ok ? "adoptDone" : "adoptFailed");
                }
                if (r.op == Op.LOCATE && p instanceof ServerPlayer server) {
                    data.putString(
                            "location",
                            Component.Serializer.toJson(
                                    PartnerLocator.find(server, r.id), server.registryAccess()));
                }
                data.putInt("order", Math.clamp(r.color & 7, 0, 4));
                data.putBoolean("carried", (r.color & 8) != 0);
                data.putBoolean("gifted", (r.color & 16) != 0);
                var hints = new HashSet<String>();
                var designs = RoleLifecycle.designs();
                for (int i = r.roles.nextSetBit(0);
                        i >= 0 && i < designs.size();
                        i = r.roles.nextSetBit(i + 1)) {
                    hints.add(designs.get(i));
                }
                TabletPages.partners(
                        p, r.page, data, r.note.trim().toLowerCase(Locale.ROOT), hints);
            }
            case SEND -> {
                var target =
                        r.name.matches("[A-Za-z0-9_]{1,16}")
                                ? p.getServer().getPlayerList().getPlayerByName(r.name)
                                : null;
                boolean ok =
                        r.color >= 0
                                && r.color < 16
                                && r.id.equals(Partners.id(p.getOffhandItem()))
                                && PartnerMail.send(p, target, DyeColor.byId(r.color), r.note);
                data.putString("result", ok ? "done" : "failed");
                TabletPages.mail(p, 0, false, data);
            }
            case MAIL, HISTORY, CLAIM, RETURN, RECALL -> {
                boolean ok =
                        switch (r.op) {
                            case CLAIM -> PartnerMail.claim(p, r.id);
                            case RETURN, RECALL -> PartnerMail.redirect(p, r.id, r.op == Op.RECALL);
                            default -> true;
                        };
                if (r.op != Op.MAIL && r.op != Op.HISTORY) {
                    data.putString("result", ok ? "done" : "failed");
                }
                data.putBoolean("sentOnly", r.op == Op.HISTORY && r.color == 1);
                TabletPages.mail(p, r.page, r.op == Op.HISTORY, data);
            }
        }
        return reply(p, false, data, challenge);
    }

    private static View reply(Player p, boolean open, CompoundTag data, Confirmation challenge) {
        if (open
                || data.contains("rows")
                        && !data.contains("location")
                        && !data.contains("action")) {
            TabletPages.header(p, data);
        }
        if (open) {
            byte[] prices = SewingMenu.snapshot();
            if (prices != null) data.putByteArray("prices", prices);
            var inventory = p.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (TabletAccess.plush(stack)) Patterns.collect(p, Bapp.role(stack));
            }
        }
        var owned = new CompoundTag();
        var learned = new CompoundTag();
        for (String role : RoleLifecycle.designs()) {
            if (Patterns.collected(p, role)) {
                owned.putBoolean(role, true);
            }
            if (Patterns.known(p, role)) {
                learned.putBoolean(role, true);
            }
        }
        var off = p.getOffhandItem();
        if (PartnerSettings.registration() && Partners.standard(off)) {
            data.putString("adopt", Partners.role(off));
        }
        if (PartnerLife.owned(p, off)) {
            data.putUUID("partner", Partners.id(off));
            data.putString("role", Partners.role(off));
        }
        data.put("owned", owned);
        data.put("learned", learned);
        var token = UUID.randomUUID();
        sessions.put(p, new Session(token, p.level().getGameTime() + SESSION_TICKS, challenge));
        return new View(token, open, data);
    }
}
