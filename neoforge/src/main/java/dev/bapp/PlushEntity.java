package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Store the full stack so names and future data components survive a placement cycle. */
public final class PlushEntity extends BlockEntity {
    public static final int HOLD_GRACE = 8;
    private Dance clock = Dance.IDLE;
    private Press press = Press.IDLE;
    private UUID holder;
    private long pressSeen;
    public Dance clock() { return clock; }
    public Press press() { return press; }

    /** One holder owns the press. Vanilla's repeated use packets only refresh that same hold. */
    public boolean startPress(Player player, long tick) {
        if (press.holding()) {
            if (player.getUUID().equals(holder)) pressSeen = tick;
            return false;
        }
        holder = player.getUUID();
        pressSeen = tick;
        press = new Press(tick, -1);
        if (clock.beat() > 0 && clock.stop() < 0 && !player.isSpectator())
            Patterns.discover(player, getBlockState().getBlock().asItem());
        sync();
        return true;
    }

    public void keepPress(Player player, long tick) {
        if (press.holding() && player.getUUID().equals(holder)) pressSeen = tick;
    }

    public void stopPress(Player player, long tick) {
        if (press.holding() && player.getUUID().equals(holder)) release(tick);
    }

    /** Stop if the holder lets go, shifts, switches away, leaves, or the heartbeat goes silent. */
    void tickHold(Level world) {
        if (!press.holding() || holder == null || !(world instanceof ServerLevel server)) return;
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(holder);
        if (player == null || player.level() != server || !player.isAlive() || player.isSpectator()
                || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || server.getGameTime() - pressSeen > HOLD_GRACE) release(server.getGameTime());
    }

    private void release(long tick) {
        press = press.stopping(tick);
        holder = null;
        sync();
    }

    private void sync() {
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
        tag.putLong("holdStart", press.start());
        tag.putLong("holdStop", press.stop());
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
        press = tag.contains("holdStart")
                ? new Press(tag.getLong("holdStart"), tag.getLong("holdStop")) : Press.IDLE;
        if (tag.contains("plush")) stored = ItemStack.parseOptional(registries, tag.getCompound("plush"));
    }
}
