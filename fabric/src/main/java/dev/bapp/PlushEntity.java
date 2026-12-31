package dev.bapp;

import dev.bapp.core.*;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class PlushEntity extends BlockEntity {
    private ItemStack stored;
    private CompoundTag unreadable;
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

    Press press = Press.IDLE;
    Dance clock = Dance.IDLE;

    PlushEntity(BlockPos pos, BlockState state) {
        super(Bapp.type, pos, state);
        // A fresh command-placed block has no item payload. Never override an existing anchor.
        stored = new ItemStack(state.getBlock());
    }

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

    void store(ItemStack stack) {
        unreadable = null;
        stored = stack.copyWithCount(1);
        restoreAction();
        if (level instanceof ServerLevel world && !standard()) {
            FabricLedger.get(world).place(stored, world, worldPosition);
        }
        setChanged();
    }

    ItemStack copy() {
        return stored.copy();
    }

    boolean readable() {
        return unreadable == null && !stored.isEmpty();
    }

    boolean standard() {
        return FabricPartners.standard(stored);
    }

    boolean validPlacement() {
        if (!readable()) {
            return false;
        }
        if (!(level instanceof ServerLevel world)) {
            return false;
        }
        var ledger = FabricLedger.get(world);
        if (standard()) {
            return ledger.occupant(world, worldPosition) == null;
        }
        return ledger.matches(stored) && ledger.at(FabricPartners.id(stored), world, worldPosition);
    }

    void removed(ServerLevel world) {
        if (standard()) {
            return;
        }
        var ledger = FabricLedger.get(world);
        if (validPlacement()) {
            ledger.remove(FabricPartners.id(stored), world, worldPosition);
        } else if (unreadable != null || !stored.isEmpty()) {
            ledger.preserve(
                    unreadable != null
                            ? unreadable
                            : (CompoundTag) stored.save(world.registryAccess()),
                    world,
                    worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (unreadable != null) {
            tag.put("stack", unreadable.get("payload").copy());
        } else if (!stored.isEmpty()) {
            tag.put("stack", stored.save(lookup));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        if (tag.contains("stack")) {
            stored = ItemStack.EMPTY;
            unreadable = new CompoundTag();
            unreadable.put("payload", tag.get("stack").copy());
            var stack = ItemStack.parse(lookup, tag.get("stack")).orElse(ItemStack.EMPTY);
            if (stack.is(getBlockState().getBlock().asItem())
                    && stack.getCount() == 1
                    && (FabricPartners.standard(stack) || FabricPartners.numbered(stack))) {
                stored = stack;
                restoreAction();
                unreadable = null;
            }
        }
        if (tag.contains("action")) {
            pinnedYaw = tag.contains("pin") ? tag.getFloat("pin") : null;
            pinHeight = tag.contains("pinHeight") ? tag.getFloat("pinHeight") : 1;
            pinStart = tag.getLong("pinStart");
            action = tag.getString("action");
            actionStart = tag.getLong("actionStart");
        }
        if (tag.contains("press")) {
            press = new Press(tag.getLong("press"), tag.getLong("release"));
        }
        if (tag.contains("beat")) {
            clock = new Dance(tag.getLong("start"), tag.getInt("beat"), tag.getLong("stop"));
        }
    }

    private UUID holder;
    private long heartbeat;

    private void sync() {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    boolean begin(Player p) {
        long now = level.getGameTime();
        expire(now);
        if (holder != null) {
            return holder.equals(p.getUUID());
        }
        holder = p.getUUID();
        PartnerLife.event(p, stored, "hug");
        VoiceCue.send(p, stored, "chat");
        heartbeat = now;
        press = new Press(now, -1);
        sync();
        return true;
    }

    void refresh(UUID player, boolean hold, long now) {
        if (!player.equals(holder)) {
            return;
        }
        if (hold) {
            heartbeat = now;
        } else {
            holder = null;
            press = press.stopping(now);
            sync();
        }
    }

    void expire(long now) {
        if (holder != null && now - heartbeat > 8) {
            refresh(holder, false, now);
        }
    }

    void music(Level world) {
        expire(world.getGameTime());
        if (world.getGameTime() % 20 == 0
                && world instanceof ServerLevel server
                && FabricPartners.numbered(stored)
                && validPlacement()) {
            PartnerLife.nearby(server, this, stored);
        }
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
        world.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        if (pinned()) {
            tag.putFloat("pin", pinnedYaw);
            if (pinHeight != 1 && level != null && level.getGameTime() - pinStart < 5) {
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
}
