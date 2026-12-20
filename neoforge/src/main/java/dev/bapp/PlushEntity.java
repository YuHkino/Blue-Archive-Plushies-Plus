package dev.bapp;

import net.minecraft.core.*;
import dev.bapp.core.Dance;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Store the full stack so names and future data components survive a placement cycle. */
public final class PlushEntity extends BlockEntity {
    private Dance clock = Dance.IDLE;
    public Dance clock() { return clock; }

    void updateMusic(Level world) {
        Dance next = Music.at(world, worldPosition);
        if (next.beat() == 0) {
            if (clock.beat() == 0 || clock.stop() >= 0) return;
            next = clock.stopping(world.getGameTime());
        }
        if (clock.equals(next)) return;
        clock = next;
        world.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // Send only the transient clock, never a copy of the stored item over the network.
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("start", clock.start());
        tag.putInt("beat", clock.beat());
        tag.putLong("stop", clock.stop());
        return tag;
    }
    private ItemStack stored = ItemStack.EMPTY;
    public PlushEntity(BlockPos pos, BlockState state) { super(Bapp.TYPE.get(), pos, state); }
    void store(ItemStack stack) { stored = stack.copyWithCount(1); setChanged(); }
    ItemStack takeCopy() {
        return stored.is(getBlockState().getBlock().asItem()) ? stored.copyWithCount(1)
                : new ItemStack(getBlockState().getBlock());
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!stored.isEmpty()) tag.put("plush", stored.save(registries));
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("beat")) {
            clock = new Dance(tag.getLong("start"), tag.getInt("beat"), tag.getLong("stop"));
        } else {
            stored = ItemStack.parseOptional(registries, tag.getCompound("plush"));
        }
    }
}
