package dev.bapp;

import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class PlushEntity extends BlockEntity {
    private ItemStack stored = ItemStack.EMPTY;
    private Tag unreadable;

    // Transient interaction. No per-doll ticker or persisted player lease.
    private static final int LEASE_TICKS = 9;
    private UUID holder;
    private long expires;
    private Press press = Press.IDLE;

    String target() {
        return Bapp.role(stored);
    }

    Press press() {
        return press;
    }

    boolean begin(UUID player, long now) {
        if (holder != null && now < expires) {
            return holder.equals(player);
        }
        holder = player;
        press = new Press(now, -1);
        expires = now + LEASE_TICKS;
        level.scheduleTick(worldPosition, getBlockState().getBlock(), LEASE_TICKS);
        sync();
        return true;
    }

    void refresh(UUID player, boolean held, long now) {
        if (!player.equals(holder)) {
            return;
        }
        if (held && now < expires) {
            expires = now + LEASE_TICKS;
        } else {
            holder = null;
            press = press.stopping(now);
            sync();
        }
    }

    void checkRelease(long now) {
        if (holder == null) {
            return;
        }
        if (now >= expires) {
            refresh(holder, false, now);
        } else {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), (int) (expires - now));
        }
    }

    private void sync() {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putLong("press", press.start());
        tag.putLong("release", press.stop());
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    PlushEntity(BlockPos pos, BlockState state) {
        super(Bapp.PLUSH.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel && Partners.numbered(stored)) {
            PartnerEvents.track(this, true);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel) {
            PartnerEvents.track(this, false);
        }
        super.setRemoved();
    }

    void store(ItemStack source) {
        stored = source.copyWithCount(1);
        if (level instanceof ServerLevel world && Partners.numbered(stored)) {
            PartnerLedger.get(world).place(stored, world, worldPosition);
            PartnerEvents.track(this, true);
        }
        unreadable = null;
        setChanged();
    }

    boolean readable() {
        return !stored.isEmpty()
                && stored.getCount() == 1
                && stored.is(getBlockState().getBlock().asItem())
                && (Partners.standard(stored) || Partners.numbered(stored));
    }

    boolean standard() {
        return Partners.standard(stored);
    }

    boolean validPlacement() {
        if (!readable()) {
            return false;
        }
        if (!(level instanceof ServerLevel world)) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        if (standard()) {
            return ledger.occupant(world, worldPosition) == null;
        }
        return ledger.matches(stored) && ledger.at(Partners.id(stored), world, worldPosition);
    }

    private boolean released;

    boolean mayDrop(ServerLevel source) {
        if (standard()) {
            return readable() && PartnerLedger.get(source).occupant(source, worldPosition) == null;
        }
        return validPlacement()
                || released
                        && level instanceof ServerLevel world
                        && PartnerLedger.get(world).matches(stored)
                        && !PartnerLedger.get(world).placed(Partners.id(stored));
    }

    void removed(ServerLevel world) {
        if (standard()) {
            return;
        }
        var ledger = PartnerLedger.get(world);
        if (validPlacement()) {
            released = true;
            ledger.remove(Partners.id(stored), world, worldPosition);
        } else if (unreadable != null || !stored.isEmpty()) {
            ledger.preserve(
                    unreadable != null
                            ? quarantineTag()
                            : (CompoundTag) stored.save(world.registryAccess()),
                    world,
                    worldPosition);
        }
    }

    private CompoundTag quarantineTag() {
        var tag = new CompoundTag();
        tag.put("stack", unreadable.copy());
        return tag;
    }

    ItemStack copy() {
        return stored.copy();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (unreadable != null) {
            tag.put("stack", unreadable.copy());
        } else if (readable()) {
            tag.put("stack", stored.save(lookup));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        if (level != null && level.isClientSide && tag.contains("press")) {
            press = new Press(tag.getLong("press"), tag.getLong("release"));
            return;
        }
        stored = ItemStack.EMPTY;
        unreadable = tag.get("stack");
        if (unreadable != null) {
            stored = ItemStack.parse(lookup, unreadable).orElse(ItemStack.EMPTY);
            if (readable()) {
                unreadable = null;
            } else {
                // Preserve bad data for diagnosis without creating a replacement.
                stored = ItemStack.EMPTY;
                unreadable = unreadable.copy();
            }
        }
    }
}
