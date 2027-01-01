package dev.bapp;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** A short-lived server offer binds each choice to the original stack or block entity. */
public record ActionWheel(UUID token, String target, String selected, boolean placed) {
    public static final int LIFETIME = 600;

    private record Offer(
            UUID token,
            long expires,
            BlockPos pos,
            PlushEntity entity,
            ItemStack original,
            ItemStack snapshot) {}

    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();

    public static final StreamCodec<FriendlyByteBuf, ActionWheel> CODEC =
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
            CHANNEL.send(packet, PacketDistributor.PLAYER.with(player));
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

    public record Choice(UUID token, String id) {
        public static final StreamCodec<FriendlyByteBuf, Choice> CODEC =
                StreamCodec.of(
                        (b, p) -> {
                            b.writeUUID(p.token);
                            b.writeUtf(p.id, Bapp.MAX_ID_LENGTH);
                        },
                        b -> new Choice(b.readUUID(), b.readUtf(Bapp.MAX_ID_LENGTH)));
    }

    private static final SimpleChannel CHANNEL =
            ChannelBuilder.named(Bapp.id("action_wheel")).networkProtocolVersion(1).simpleChannel();
    public static Consumer<ActionWheel> display;

    public static void send(UUID token, String id) {
        CHANNEL.send(new Choice(token, id), PacketDistributor.SERVER.noArg());
    }

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedOutEvent e) -> OFFERS.remove(e.getEntity()));
        CHANNEL.messageBuilder(ActionWheel.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> CODEC.encode(buf, msg))
                .decoder(CODEC::decode)
                .consumerMainThread((msg, context) -> display.accept(msg))
                .add();
        CHANNEL.messageBuilder(Choice.class, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> Choice.CODEC.encode(buf, msg))
                .decoder(Choice.CODEC::decode)
                .consumerMainThread(
                        (msg, context) -> {
                            var player = context.getSender();
                            if (player == null || player.hasDisconnected()) return;
                            boolean ok = choose(player, msg.token, msg.id);
                            player.displayClientMessage(
                                    PartnerCommands.text(ok ? "motion.applied" : "motion.rejected"),
                                    true);
                        })
                .add();
    }
}
