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

    static int index(int requested,int size) { return Math.clamp(requested,0,Math.max(0,size-1)); }
    public record Page(List<net.minecraft.nbt.CompoundTag> rows,int index,int total) {}
    public record Cursor(Progress.Reply reply,int partner,int partners,int mail,int messages,int request) {
        static final StreamCodec<RegistryFriendlyByteBuf,Cursor> CODEC=StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> Progress.Reply.values()[i],Progress.Reply::ordinal),Cursor::reply,
            ByteBufCodecs.VAR_INT,Cursor::partner,ByteBufCodecs.VAR_INT,Cursor::partners,
            ByteBufCodecs.VAR_INT,Cursor::mail,ByteBufCodecs.VAR_INT,Cursor::messages,ByteBufCodecs.VAR_INT,Cursor::request,Cursor::new);
    }
    /** One bounded snapshot for the opener. Books contain no player data. */
    public record Progress(List<String> collected,List<String> learned,List<net.minecraft.nbt.CompoundTag> companions,
                           List<net.minecraft.nbt.CompoundTag> desk,String offhand,Cursor cursor) implements CustomPacketPayload {
        public enum Reply { OPEN, REFRESH, DONE, FAILED, PARTNERS, MAIL }
        public Reply reply() { return cursor.reply(); }
        public Progress(List<String> collected,List<String> learned) { this(collected,learned,List.of(),List.of(),"",new Cursor(Reply.OPEN,0,0,0,0,0)); }
        private static final Type<Progress> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Bapp.ID,"handbook"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Progress> CODEC=StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::collected,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(4096)),Progress::learned,
            ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(64)),Progress::companions,
            ByteBufCodecs.COMPOUND_TAG.apply(ByteBufCodecs.list(128)),Progress::desk,
            ByteBufCodecs.stringUtf8(36),Progress::offhand,
            Cursor.CODEC,Progress::cursor,
            Progress::new);
        public static Consumer<Progress> receive=ignored -> {};
        public Type<Progress> type() { return TYPE; }
        public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("6").playToClient(TYPE,CODEC,(packet,ctx) -> receive.accept(packet));
        }
        public static Progress snapshot(Player player) {
            return snapshot(player,Reply.OPEN);
        }
        public static Progress snapshot(Player player,Reply reply) {
            return snapshot(player,reply,0);
        }
        public static Progress snapshot(Player player,Reply reply,int requested) {
            return snapshot(player,reply,requested,Companions.Query.DEFAULT);
        }
        public static Progress snapshot(Player player,Reply reply,int requested,Companions.Query query) {
            if(reply==Reply.PARTNERS) return partners(player,requested,query,0);
            var desk=ServiceDesk.of(player).page(player,reply==Reply.MAIL?requested:0);
            if(reply==Reply.MAIL) return new Progress(List.of(),List.of(),List.of(),desk.rows(),"",
                    new Cursor(reply,0,0,desk.index(),desk.total(),0));
            var ids=Bapp.PLUSHIES.keySet();
            var companions=Companions.page(player,0);
            return new Progress(ids.stream().filter(id -> Patterns.collected(player,id)).toList(),
                    ids.stream().filter(id -> Patterns.known(player,id)).toList(),companions.rows(),
                    desk.rows(),java.util.Objects.toString(Companions.id(player.getOffhandItem()),""),
                    new Cursor(reply,companions.index(),companions.total(),desk.index(),desk.total(),0));
        }
        static Progress partners(Player player,int requested,Companions.Query query,int request) {
            var page=Companions.query(player,requested,query);
            return new Progress(List.of(),List.of(),page.rows(),List.of(),"",
                    new Cursor(Reply.PARTNERS,page.index(),page.total(),0,0,request));
        }
        public Progress mergePage(Progress old) {
            if(reply()!=Reply.MAIL && reply()!=Reply.PARTNERS) return this;
            boolean partners=reply()==Reply.PARTNERS;
            var a=partners?this:old;
            var b=partners?old:this;
            return new Progress(old.collected,old.learned,a.companions,b.desk,old.offhand,
                    new Cursor(reply(),a.cursor.partner,a.cursor.partners,b.cursor.mail,b.cursor.messages,cursor.request));
        }
    }
}
