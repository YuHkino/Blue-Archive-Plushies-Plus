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
    private ItemStack stored=ItemStack.EMPTY;
    Press press=Press.IDLE;
    Dance clock=Dance.IDLE;

    PlushEntity(BlockPos pos,BlockState state) { super(Bapp.type,pos,state); }
    void store(ItemStack stack) { stored=stack.copyWithCount(1); setChanged(); }
    ItemStack copy() { return stored.isEmpty()?new ItemStack(getBlockState().getBlock()):stored.copy(); }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        if(!stored.isEmpty()) tag.put("stack",stored.save(lookup));
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if(tag.contains("stack")) {
            var stack=ItemStack.parse(lookup,tag.get("stack")).orElseThrow();
            if(!stack.is(getBlockState().getBlock().asItem()) || stack.getCount()!=1)
                throw new IllegalStateException("Invalid stored plush");
            stored=stack;
        }
        if(tag.contains("beat")) clock=new Dance(tag.getLong("start"),tag.getInt("beat"),tag.getLong("stop"));
    }
    void music(Level world) {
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
