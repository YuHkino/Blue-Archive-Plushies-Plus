package dev.bapp;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class TabletItem extends Item {
    public TabletItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server && server.connection != null) {
            Companions.award(server, "schale_tablet");
            PacketDistributor.sendToPlayer(server, Progress.home(server));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    static int index(int requested, int size) {
        return Math.clamp(requested, 0, Math.max(0, size - 1));
    }

    public record Page(List<CompoundTag> rows, int index, int total) {}

    public record Cursor(
            Progress.Reply reply,
            int partner,
            int partners,
            int mail,
            int messages,
            int request,
            String featured,
            int homeTotal) {
        Cursor(
                Progress.Reply reply,
                int partner,
                int partners,
                int mail,
                int messages,
                int request) {
            this(reply, partner, partners, mail, messages, request, "", partners);
        }

        static final StreamCodec<RegistryFriendlyByteBuf, Cursor> CODEC =
                StreamCodec.of(
                        (b, c) -> {
                            b.writeEnum(c.reply);
                            b.writeVarInt(c.partner);
                            b.writeVarInt(c.partners);
                            b.writeVarInt(c.mail);
                            b.writeVarInt(c.messages);
                            b.writeVarInt(c.request);
                            b.writeUtf(c.featured, Bapp.MAX_ID_LENGTH);
                            b.writeVarInt(c.homeTotal);
                        },
                        b ->
                                new Cursor(
                                        b.readEnum(Progress.Reply.class),
                                        b.readVarInt(),
                                        b.readVarInt(),
                                        b.readVarInt(),
                                        b.readVarInt(),
                                        b.readVarInt(),
                                        b.readUtf(Bapp.MAX_ID_LENGTH),
                                        b.readVarInt()));
    }

    /** One bounded snapshot for the opener. Books contain no player data. */
    public record Progress(
            List<String> collected,
            List<String> learned,
            List<CompoundTag> companions,
            List<CompoundTag> desk,
            String offhand,
            Cursor cursor)
            implements CustomPacketPayload, TabletRoster.CollectionData {
        public enum Reply {
            OPEN,
            REFRESH,
            DONE,
            FAILED,
            PARTNERS,
            MAIL,
            BUSY
        }

        public Reply reply() {
            return cursor.reply();
        }

        public Progress(List<String> collected, List<String> learned) {
            this(
                    collected,
                    learned,
                    List.of(),
                    List.of(),
                    "",
                    new Cursor(Reply.OPEN, 0, 0, 0, 0, 0));
        }

        private static final Type<Progress> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID, "tablet_progress"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Progress> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH)
                                .apply(ByteBufCodecs.list(Bapp.MAX_DESIGNS)),
                        Progress::collected,
                        ByteBufCodecs.stringUtf8(Bapp.MAX_ID_LENGTH)
                                .apply(ByteBufCodecs.list(Bapp.MAX_DESIGNS)),
                        Progress::learned,
                        ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(64)),
                        Progress::companions,
                        ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(128)),
                        Progress::desk,
                        ByteBufCodecs.stringUtf8(36),
                        Progress::offhand,
                        Cursor.CODEC,
                        Progress::cursor,
                        Progress::new);
        public static Consumer<Progress> receive = ignored -> {};

        public Type<Progress> type() {
            return TYPE;
        }

        public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar(RoleLifecycle.protocol())
                    .playToClient(TYPE, CODEC, (packet, ctx) -> receive.accept(packet));
        }

        static Progress home(Player player) {
            var ids = RoleLifecycle.designs();
            var header =
                    CompanionProfiles.header(player, ServiceDesk.of(player).messageCount(player));
            return new Progress(
                    ids.stream().filter(id -> Patterns.collected(player, id)).toList(),
                    ids.stream().filter(id -> Patterns.known(player, id)).toList(),
                    List.of(),
                    List.of(),
                    Registration.preview(player),
                    header);
        }

        public static Progress snapshot(Player player) {
            return snapshot(player, Reply.OPEN);
        }

        public static Progress snapshot(Player player, Reply reply) {
            return snapshot(player, reply, 0);
        }

        public static Progress snapshot(Player player, Reply reply, int requested) {
            return snapshot(player, reply, requested, Companions.Query.DEFAULT);
        }

        public static Progress snapshot(
                Player player, Reply reply, int requested, Companions.Query query) {
            if (reply == Reply.PARTNERS) {
                return partners(player, requested, query, 0);
            }
            var desk = ServiceDesk.of(player).page(player, reply == Reply.MAIL ? requested : 0);
            if (reply == Reply.MAIL) {
                return new Progress(
                        List.of(),
                        List.of(),
                        List.of(),
                        desk.rows(),
                        "",
                        new Cursor(reply, 0, 0, desk.index(), desk.total(), 0));
            }
            var ids = RoleLifecycle.designs();
            var companions = Companions.page(player, 0);
            return new Progress(
                    ids.stream().filter(id -> Patterns.collected(player, id)).toList(),
                    ids.stream().filter(id -> Patterns.known(player, id)).toList(),
                    companions.rows(),
                    desk.rows(),
                    Registration.preview(player),
                    new Cursor(
                            reply,
                            companions.index(),
                            companions.total(),
                            desk.index(),
                            desk.total(),
                            0));
        }

        static Progress partners(
                Player player, int requested, Companions.Query query, int request) {
            var page = Companions.query(player, requested, query);
            var summary = CompanionProfiles.header(player, 0);
            var collection =
                    requested == 0
                            ? RoleLifecycle.designs().stream()
                                    .filter(id -> Patterns.collected(player, id))
                                    .toList()
                            : List.<String>of();
            return new Progress(
                    collection,
                    List.of(),
                    page.rows(),
                    List.of(),
                    Registration.preview(player),
                    new Cursor(
                            Reply.PARTNERS,
                            page.index(),
                            page.total(),
                            0,
                            0,
                            request,
                            summary.featured(),
                            summary.partners()));
        }

        Progress correlated(int request) {
            return new Progress(
                    collected,
                    learned,
                    companions,
                    desk,
                    offhand,
                    new Cursor(
                            reply(),
                            cursor.partner,
                            cursor.partners,
                            cursor.mail,
                            cursor.messages,
                            request,
                            cursor.featured,
                            cursor.homeTotal));
        }

        public TabletView view() {
            return new TabletView(
                    collected,
                    learned,
                    companions,
                    desk,
                    offhand,
                    new TabletView.Cursor(
                            TabletView.Reply.valueOf(reply().name()),
                            cursor.partner,
                            cursor.partners,
                            cursor.mail,
                            cursor.messages,
                            cursor.request,
                            cursor.featured,
                            cursor.homeTotal));
        }

        public Progress mergePage(Progress old) {
            if (reply() != Reply.MAIL && reply() != Reply.PARTNERS) {
                return this;
            }
            var merged = view().mergePage(old.view());
            var c = merged.cursor();
            return new Progress(
                    merged.collected(),
                    merged.learned(),
                    merged.companions(),
                    merged.desk(),
                    merged.offhand(),
                    new Cursor(
                            reply(),
                            c.partner(),
                            c.partners(),
                            c.mail(),
                            c.messages(),
                            c.request(),
                            c.featured(),
                            c.homeTotal()));
        }
    }
}
