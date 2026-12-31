package dev.bapp;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/** Clients send bounded intentions only. Each reply replaces the one-use session token. */
final class TabletNetwork {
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
            UUID token, Op op, UUID id, int page, String name, String note, int color, BitSet roles)
            implements CustomPacketPayload {
        Request(UUID token, Op op, UUID id, int page, String name, String note, int color) {
            this(token, op, id, page, name, note, color, new BitSet());
        }

        static final Type<Request> TYPE = new Type<>(Bapp.id("tablet_request_v2"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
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

        public Type<Request> type() {
            return TYPE;
        }
    }

    record View(UUID token, boolean open, CompoundTag data) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(Bapp.id("tablet_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC =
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

        public Type<View> type() {
            return TYPE;
        }
    }

    private record Confirmation(UUID id, String ticket, long expires, ItemStack original) {}

    private record Session(UUID token, long expires, Confirmation confirmation) {}

    private static final Map<Player, Session> sessions = new WeakHashMap<>();

    static void init() {
        PayloadTypeRegistry.playC2S().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.playS2C().register(View.TYPE, View.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                Request.TYPE,
                (request, context) -> {
                    var p = context.player();
                    var reply = handle(p, request);
                    if (reply != null) {
                        ServerPlayNetworking.send(p, reply);
                    }
                });
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> sessions.remove(handler.player));
    }

    static void open(ServerPlayer p) {
        if (!allowed(p) || !ServerPlayNetworking.canSend(p, View.TYPE)) {
            return;
        }
        if (p.getCooldowns().isOnCooldown(Bapp.TABLET)) {
            return;
        }
        p.getCooldowns().addCooldown(Bapp.TABLET, 5);
        PartnerLife.award(p, "schale_tablet");
        ServerPlayNetworking.send(p, start(p));
    }

    private static boolean allowed(Player p) {
        return p.isAlive()
                && !p.isSpectator()
                && p.isHolding(Bapp.TABLET)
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
                if (r.id.equals(FabricPartners.id(stack)) && PartnerLife.owned(p, stack)) {
                    challenge =
                            new Confirmation(
                                    r.id,
                                    UUID.randomUUID().toString(),
                                    p.level().getGameTime() + 200,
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
                    boolean ok = verified && FabricPartners.manage(p, r.id, retire);
                    data.putString("action", ok ? (retire ? "released" : "erased") : "failed");
                    data.putString(
                            "result", ok ? (retire ? "retireDone" : "eraseDone") : "deleteFailed");
                }
                if (r.op == Op.ADOPT) {
                    boolean ok =
                            r.name.equals(FabricPartners.role(p.getOffhandItem()))
                                    && FabricPartners.adopt(p);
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
                                && r.id.equals(FabricPartners.id(p.getOffhandItem()))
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
        Patterns.inventory(p);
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
        if (PartnerSettings.registration() && FabricPartners.standard(off)) {
            data.putString("adopt", FabricPartners.role(off));
        }
        if (PartnerLife.owned(p, off)) {
            data.putUUID("partner", FabricPartners.id(off));
            data.putString("role", FabricPartners.role(off));
        }
        data.put("owned", owned);
        data.put("learned", learned);
        var token = UUID.randomUUID();
        sessions.put(p, new Session(token, p.level().getGameTime() + 12000, challenge));
        return new View(token, open, data);
    }
}
