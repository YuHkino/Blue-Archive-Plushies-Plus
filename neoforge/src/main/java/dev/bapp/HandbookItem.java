package dev.bapp;

import java.util.List;
import java.util.function.Consumer;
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

public final class HandbookItem extends Item {
    public HandbookItem() { super(new Properties().stacksTo(1)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        if (player instanceof ServerPlayer server && server.connection!=null) {
            Companions.award(server,"book");
            PacketDistributor.sendToPlayer(server,Progress.snapshot(server));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }

    /** One read-only snapshot for the opener. Books contain no player data. */
    public record Progress(List<String> collected,List<String> learned,List<net.minecraft.nbt.CompoundTag> companions,
                           List<net.minecraft.nbt.CompoundTag> desk,String offhand,Reply reply) implements CustomPacketPayload {
        public enum Reply { OPEN, REFRESH, DONE, FAILED }
        public Progress(List<String> collected,List<String> learned) { this(collected,learned,List.of(),List.of(),"",Reply.OPEN); }
        private static final Type<Progress> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"handbook"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Progress> CODEC=StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::collected,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::learned,
            ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(64)),Progress::companions,
            ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(128)),Progress::desk,
            ByteBufCodecs.stringUtf8(36),Progress::offhand,
            ByteBufCodecs.idMapper(i -> Reply.values()[i],Reply::ordinal),Progress::reply,
            Progress::new);
        public static Consumer<Progress> receive=ignored -> {};
        public Type<Progress> type() { return TYPE; }
        public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("4").playToClient(TYPE,CODEC,(packet,ctx) -> receive.accept(packet));
        }
        public static Progress snapshot(Player player) {
            return snapshot(player,Reply.OPEN);
        }
        public static Progress snapshot(Player player,Reply reply) {
            var ids=Bapp.PLUSHIES.keySet();
            var companions=Companions.snapshot(player);
            return new Progress(ids.stream().filter(id -> Patterns.collected(player,id)).toList(),
                    ids.stream().filter(id -> Patterns.known(player,id)).toList(),companions,
                    ServiceDesk.of(player).snapshot(player),java.util.Objects.toString(Companions.id(player.getOffhandItem()),""),reply);
        }
    }
}
