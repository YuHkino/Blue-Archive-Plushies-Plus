package dev.bapp;

import dev.bapp.core.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class PlushEntity extends BlockEntity {
    private ItemStack stored;
    private CompoundTag unreadable;
    Press press=Press.IDLE;
    Dance clock=Dance.IDLE;

    PlushEntity(BlockPos pos,BlockState state) {
        super(Bapp.type,pos,state);
        // A fresh command-placed block has no item payload. Never override an existing anchor.
        stored=new ItemStack(state.getBlock());
    }
    String target() {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
    }
    void store(ItemStack stack) {
        unreadable=null;
        stored=stack.copyWithCount(1);
        if(level instanceof net.minecraft.server.level.ServerLevel world && !standard())
            FabricLedger.get(world).place(stored,world,worldPosition);
        setChanged();
    }
    ItemStack copy() { return stored.copy(); }
    boolean readable() { return unreadable==null && !stored.isEmpty(); }
    boolean standard() { return FabricPartners.standard(stored); }
    boolean validPlacement() {
        if(!readable()) return false;
        if(!(level instanceof net.minecraft.server.level.ServerLevel world)) return false;
        var ledger=FabricLedger.get(world);
        if(standard()) return ledger.occupant(world,worldPosition)==null;
        return ledger.matches(stored) && ledger.at(FabricPartners.id(stored),world,worldPosition);
    }
    void removed(net.minecraft.server.level.ServerLevel world) {
        if(standard()) return;
        var ledger=FabricLedger.get(world);
        if(validPlacement()) ledger.remove(FabricPartners.id(stored),world,worldPosition);
        else if(unreadable!=null || !stored.isEmpty())
            ledger.preserve(unreadable!=null?unreadable:(CompoundTag)stored.save(world.registryAccess()),world,worldPosition);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        if(unreadable!=null) tag.put("stack",unreadable.get("payload").copy());
        else if(!stored.isEmpty()) tag.put("stack",stored.save(lookup));
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if(tag.contains("stack")) {
            stored=ItemStack.EMPTY;
            unreadable=new CompoundTag();
            unreadable.put("payload",tag.get("stack").copy());
            var stack=ItemStack.parse(lookup,tag.get("stack")).orElse(ItemStack.EMPTY);
            if(stack.is(getBlockState().getBlock().asItem()) && stack.getCount()==1
                    && (FabricPartners.standard(stack) || FabricPartners.numbered(stack))) {
                stored=stack;
                unreadable=null;
            }
        }
        if(tag.contains("beat")) clock=new Dance(tag.getLong("start"),tag.getInt("beat"),tag.getLong("stop"));
    }
    void music(Level world) {
        if(world.getGameTime()%20==0 && world instanceof net.minecraft.server.level.ServerLevel server
                && FabricPartners.numbered(stored) && validPlacement())
            PartnerLife.nearby(server,this,stored);
        var next=Music.at(world,worldPosition);
        if(next.beat()==0 && clock.beat()>0) {
            if(clock.stop()>=0) return;
            next=clock.stopping(world.getGameTime());
        }
        if(next.equals(clock)) return;
        clock=next;
        world.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putLong("start",clock.start());
        tag.putInt("beat",clock.beat());
        tag.putLong("stop",clock.stop());
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
