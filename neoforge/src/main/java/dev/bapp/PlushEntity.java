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
    public static final int PRESS_BEAT = 12;
    public static final int PRESS_TICKS = 72;
    private Dance clock = Dance.IDLE;
    private Dance press = Dance.IDLE;
    public Dance clock() { return clock; }
    public Dance press() { return press; }

    /** A voice-triggered squash uses the music bounce without its turn. The server owns the clock. */
    void startPress(long tick) {
        press = new Dance(tick, PRESS_BEAT, tick + PRESS_TICKS - Dance.TAIL_TICKS);
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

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
        tag.putLong("pressStart", press.start());
        tag.putInt("pressBeat", press.beat());
        tag.putLong("pressStop", press.stop());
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
        clock = tag.contains("start")
                ? new Dance(tag.getLong("start"), tag.getInt("beat"), tag.getLong("stop")) : Dance.IDLE;
        press = tag.contains("pressStart")
                ? new Dance(tag.getLong("pressStart"), tag.getInt("pressBeat"), tag.getLong("pressStop")) : Dance.IDLE;
        if (tag.contains("plush")) stored = ItemStack.parseOptional(registries, tag.getCompound("plush"));
    }
}
