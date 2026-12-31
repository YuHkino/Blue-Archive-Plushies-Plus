package dev.bapp;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A short-lived server offer binds each choice to the original stack or block entity. */
public record ActionWheel(UUID token, String target, String selected, boolean placed)
        implements CustomPacketPayload {
    private static final Type<ActionWheel> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "action_wheel"));
    public static Consumer<ActionWheel> receive = ignored -> {};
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
        var stack = entity == null ? player.getOffhandItem() : entity.takeCopy();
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
            PacketDistributor.sendToPlayer(player, packet);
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
            if (!ItemStack.matches(entity.takeCopy(), offer.snapshot)) {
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
        PacketDistributor.sendToServer(new Choice(token, id));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(TYPE, CODEC, (p, ctx) -> receive.accept(p));
        registrar.playToServer(
                Choice.TYPE,
                Choice.CODEC,
                (p, ctx) -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        var offer = OFFERS.get(player);
                        boolean expired =
                                offer == null
                                        || !offer.token.equals(p.token)
                                        || offer.expires <= player.level().getGameTime();
                        boolean pinned =
                                offer != null && offer.entity != null && offer.entity.pinned();
                        boolean ok = choose(player, p.token, p.id);
                        player.displayClientMessage(
                                Component.translatable(
                                        Bapp.ID
                                                + (expired
                                                        ? ".motion.expired"
                                                        : !ok
                                                                ? ".motion.rejected"
                                                                : pinned
                                                                        ? ".motion.pinned"
                                                                        : ".motion.applied")),
                                true);
                    }
                });
    }
}
