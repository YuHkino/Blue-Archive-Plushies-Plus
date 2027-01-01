package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.MusicWheel;
import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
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

    private static final int PIN_SETTLE_TICKS = 5;
    private Float pinnedYaw;
    private long pinStart;
    private float pinHeight = 1;

    public Dance.Pose dancePose(long tick, float partial) {
        return pinned()
                ? Dance.pinned(pinHeight, tick - pinStart + partial)
                : clock.sample(tick, partial);
    }

    public boolean pinned() {
        return pinnedYaw != null;
    }

    public float yaw(float danceDegrees) {
        return pinned()
                ? pinnedYaw
                : danceDegrees - 22.5f * getBlockState().getValue(PlushBlock.ROTATION);
    }

    boolean togglePin(long tick) {
        if (!validPlacement() || !RoleLifecycle.interactive(target())) {
            return false;
        }
        pinStart = tick;
        var pose = clock.sample(tick, 0);
        float degrees = pose.degrees();
        pinHeight = pinned() ? 1 : pose.height();
        var selected = Motions.catalogue().wheel().resolve(target(), action);
        if (!pinned()
                && selected.clip() != null
                && (!selected.oneShot() || actionStart != Long.MIN_VALUE)) {
            var time = selected.time(clock, actionStart, tick, 0);
            if (time.isPresent()) {
                // Custom clips replace the music pose; preserve root yaw, not the hidden dance
                // clock.
                degrees = (float) selected.clip().root().sample(time.getAsDouble()).rotation().y();
                pinHeight = 1;
            }
        }
        pinnedYaw = pinned() ? null : Float.valueOf(Mth.wrapDegrees(yaw(degrees)));
        actionStart = Long.MIN_VALUE;
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stored,
                tag -> {
                    if (pinned()) {
                        tag.putFloat(PosePin.ANGLE, pinnedYaw);
                    } else {
                        tag.remove(PosePin.ANGLE);
                    }
                });
        setChanged();
        sync();
        return pinned();
    }

    private void readPin() {
        pinnedYaw =
                PosePin.pinned(stored)
                        ? Float.valueOf(
                                stored.get(DataComponents.CUSTOM_DATA)
                                        .copyTag()
                                        .getFloat(PosePin.ANGLE))
                        : null;
        if (pinnedYaw != null && !Float.isFinite(pinnedYaw)) {
            pinnedYaw = null;
        }
    }

    Dance clock = Dance.IDLE;
    String action = MusicWheel.DEFAULT;
    long actionStart = Long.MIN_VALUE;

    String action() {
        return action;
    }

    boolean selectAction(String id, long tick) {
        if (!validPlacement() || !RoleLifecycle.interactive(target())) {
            return false;
        }
        var next = Motions.catalogue().wheel().resolve(target(), id);
        if (!next.id().equals(id)) {
            return false;
        }
        Motions.select(stored, id);
        action = id;
        actionStart = next.oneShot() && !pinned() ? tick : Long.MIN_VALUE;
        setChanged();
        sync();
        return true;
    }

    private void restoreAction() {
        readPin();
        action = Motions.catalogue().wheel().resolve(target(), Motions.selected(stored)).id();
        actionStart = Long.MIN_VALUE;
    }

    String target() {
        return BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
    }

    Press press() {
        return press;
    }

    boolean begin(UUID player, long now) {
        if (holder != null && now < expires) {
            return holder.equals(player);
        }
        holder = player;
        if (level instanceof ServerLevel server) {
            VoiceCue.send(server.getPlayerByUUID(player), stored, "chat");
        }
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

    void followMusic(Level world) {
        var next = Music.at(world, worldPosition);
        if (next.beat() == 0 && clock.beat() > 0) {
            if (clock.stop() >= 0) {
                return;
            }
            next = clock.stopping(world.getGameTime());
        }
        if (next.equals(clock)) {
            return;
        }
        clock = next;
        sync();
    }

    private void sync() {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (pinned()) {
            tag.putFloat("pin", pinnedYaw);
            if (pinHeight != 1
                    && level != null
                    && level.getGameTime() - pinStart < PIN_SETTLE_TICKS) {
                tag.putLong("pinStart", pinStart);
                tag.putFloat("pinHeight", pinHeight);
            }
        }
        tag.putString("action", action);
        tag.putLong("actionStart", actionStart);
        tag.putLong("press", press.start());
        tag.putLong("release", press.stop());
        tag.putLong("start", clock.start());
        tag.putInt("beat", clock.beat());
        tag.putLong("stop", clock.stop());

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
        if (level instanceof ServerLevel) Music.track(this, true);
        if (level instanceof ServerLevel && Partners.numbered(stored)) {
            PartnerEvents.track(this, true);
        }
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel) Music.track(this, false);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel) {
            PartnerEvents.track(this, false);
        }
        if (level instanceof ServerLevel) Music.track(this, false);
        super.setRemoved();
    }

    void store(ItemStack source) {
        stored = source.copyWithCount(1);
        restoreAction();
        if (level instanceof ServerLevel world && Partners.numbered(stored)) {
            PartnerLedger.get(world).place(stored, world, worldPosition);
            PartnerEvents.track(this, true);
        }
        unreadable = null;
        setChanged();
        if (level != null) sync();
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
            if (tag.contains("action")) {
                pinnedYaw = tag.contains("pin") ? tag.getFloat("pin") : null;
                pinHeight = tag.contains("pinHeight") ? tag.getFloat("pinHeight") : 1;
                pinStart = tag.getLong("pinStart");
                action = tag.getString("action");
                actionStart = tag.getLong("actionStart");
            }
            press = new Press(tag.getLong("press"), tag.getLong("release"));
            if (tag.contains("beat")) {
                clock = new Dance(tag.getLong("start"), tag.getInt("beat"), tag.getLong("stop"));
            }

            return;
        }
        stored = ItemStack.EMPTY;
        unreadable = tag.get("stack");
        if (unreadable != null) {
            stored = ItemStack.parse(lookup, unreadable).orElse(ItemStack.EMPTY);
            if (readable()) {
                unreadable = null;
                restoreAction();
            } else {
                // Preserve bad data for diagnosis without creating a replacement.
                stored = ItemStack.EMPTY;
                unreadable = unreadable.copy();
            }
        }
    }
}
