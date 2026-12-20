package dev.bapp;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Store the full stack so names and future data components survive a placement cycle. */
public final class PlushEntity extends BlockEntity {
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
        stored = ItemStack.parseOptional(registries, tag.getCompound("plush"));
    }
}
