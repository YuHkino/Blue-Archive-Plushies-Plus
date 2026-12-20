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
        if (player instanceof ServerPlayer server && server.connection!=null)
            PacketDistributor.sendToPlayer(server,Progress.snapshot(server));
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }

    /** One read-only snapshot for the opener. Books contain no player data. */
    public record Progress(List<String> collected,List<String> learned,boolean free) implements CustomPacketPayload {
        private static final Type<Progress> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"handbook"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Progress> CODEC=StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::collected,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::learned,
            ByteBufCodecs.BOOL,Progress::free,Progress::new);
        public static Consumer<Progress> receive=ignored -> {};
        public Type<Progress> type() { return TYPE; }
        public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(TYPE,CODEC,(packet,ctx) -> receive.accept(packet));
        }
        public static Progress snapshot(Player player) {
            var ids=Bapp.PLUSHIES.keySet();
            return new Progress(ids.stream().filter(id -> Patterns.collected(player,id)).toList(),
                    ids.stream().filter(id -> Patterns.known(player,id)).toList(),Patterns.first(player));
        }
    }
}
