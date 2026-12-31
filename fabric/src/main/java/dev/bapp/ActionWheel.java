package dev.bapp;

import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A short-lived server offer binds each choice to the original stack or block entity. */
public record ActionWheel(UUID token, String target, String selected, boolean placed)
        implements CustomPacketPayload {
    public static final Type<ActionWheel> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "action_wheel"));
    public static final int LIFETIME = 600;

    private record Offer(
            UUID token,
            long expires,
            BlockPos pos,
            PlushEntity entity,
            ItemStack original,
            ItemStack snapshot) {}

    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();

    public Type<ActionWheel> type() {
        return TYPE;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ActionWheel> CODEC =
            StreamCodec.of(
                    (b, p) -> {
                        b.writeUUID(p.token);
                        b.writeUtf(p.target, Bapp.MAX_ID_LENGTH);
                        b.writeUtf(p.selected, Bapp.MAX_ID_LENGTH);
                        b.writeBoolean(p.placed);
                    },
                    b ->
                            new ActionWheel(
                                    b.readUUID(),
                                    b.readUtf(Bapp.MAX_ID_LENGTH),
                                    b.readUtf(Bapp.MAX_ID_LENGTH),
                                    b.readBoolean()));

    public static ActionWheel offer(ServerPlayer player, PlushEntity entity) {
        if (!ActionController.permitted(player, entity)) {
            throw new IllegalArgumentException("Invalid wheel target");
        }
        var stack = entity == null ? player.getOffhandItem() : entity.copy();
        UUID token = UUID.randomUUID();
        OFFERS.put(
                player,
                new Offer(
                        token,
                        player.level().getGameTime() + LIFETIME,
                        entity == null ? null : entity.getBlockPos().immutable(),
                        entity,
                        stack,
                        stack.copy()));
        String target = Motions.target(stack);
        String selected =
                Motions.catalogue()
                        .wheel()
                        .resolve(target, entity == null ? Motions.selected(stack) : entity.action())
                        .id();
        return new ActionWheel(token, target, selected, entity != null);
    }

    static void open(ServerPlayer player, PlushEntity entity) {
        var packet = offer(player, entity);
        if (player.connection != null) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    public static boolean choose(ServerPlayer player, UUID token, String id) {
        Offer offer = OFFERS.get(player);
        if (offer == null || !offer.token.equals(token)) {
            return false;
        }
        OFFERS.remove(player);
        if (offer.expires <= player.level().getGameTime()) {
            return false;
        }
        PlushEntity entity = null;
        if (offer.entity != null) {
            if (!player.level().hasChunkAt(offer.pos)
                    || player.level().getBlockEntity(offer.pos) != offer.entity) {
                return false;
            }
            entity = offer.entity;
            if (!ItemStack.matches(entity.copy(), offer.snapshot)) {
                return false;
            }
        } else if (player.getOffhandItem() != offer.original
                || !ItemStack.matches(offer.original, offer.snapshot)) {
            return false;
        }
        return ActionController.choose(player, entity, id);
    }

    public record Choice(UUID token, String id) implements CustomPacketPayload {
        private static final Type<Choice> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "action_choice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC =
                StreamCodec.of(
                        (b, p) -> {
                            b.writeUUID(p.token);
                            b.writeUtf(p.id, Bapp.MAX_ID_LENGTH);
                        },
                        b -> new Choice(b.readUUID(), b.readUtf(Bapp.MAX_ID_LENGTH)));

        public Type<Choice> type() {
            return TYPE;
        }
    }

    public static void send(UUID token, String id) {
        ClientPlayNetworking.send(new Choice(token, id));
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        PayloadTypeRegistry.playC2S().register(Choice.TYPE, Choice.CODEC);
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> OFFERS.remove(handler.player));
        ServerPlayNetworking.registerGlobalReceiver(
                Choice.TYPE,
                (msg, ctx) -> {
                    var player = ctx.player();
                    boolean ok = choose(player, msg.token, msg.id);
                    player.displayClientMessage(
                            PartnerCommands.text(ok ? "motion.applied" : "motion.rejected"), true);
                });
    }
}
