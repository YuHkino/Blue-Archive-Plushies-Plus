package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.MusicWheel;
import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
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

    public Dance clock() {
        return clock;
    }

    public Press press() {
        return press;
    }

    private String action = MusicWheel.DEFAULT;
    private long actionStart = Long.MIN_VALUE;

    public String action() {
        return action;
    }

    public long actionStart() {
        return actionStart;
    }

    public String target() {
        return BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
    }

    boolean selectAction(String id, long tick) {
        if (unreadable() || !RoleLifecycle.interactive(target())) {
            return false;
        }
        var next = Motions.catalogue().wheel().resolve(target(), id);
        if (!next.id().equals(id)) {
            return false;
        }
        if (stored.isEmpty()) {
            stored = takeCopy();
        }
        Motions.select(stored, id);
        action = id;
        actionStart = next.oneShot() && !pinned() ? tick : Long.MIN_VALUE;
        setChanged();
        sync();
        return true;
    }

    /** One holder owns the press. Vanilla's repeated use packets only refresh that same hold. */
    public boolean startPress(Player player, long tick) {
        if (!allowed(player) || !RoleLifecycle.interactive(target())) {
            return false;
        }
        if (press.holding()) {
            if (player.getUUID().equals(holder)) {
                pressSeen = tick;
            }
            return false;
        }
        holder = player.getUUID();
        pressSeen = tick;
        press = new Press(tick, -1);
        interaction(player, "hug");
        VariantUnlocks.press(player, target(), clock.beat() > 0 && clock.stop() < 0, this);
        sync();
        return true;
    }

    public void keepPress(Player player, long tick) {
        if (press.holding() && player.getUUID().equals(holder)) {
            pressSeen = tick;
        }
    }

    public void stopPress(Player player, long tick) {
        if (press.holding() && player.getUUID().equals(holder)) {
            release(tick);
        }
    }

    /** Stop if the holder lets go, shifts, switches away, leaves, or the heartbeat goes silent. */
    public boolean allowed(Player p) {
        return !unreadable() && ServiceDesk.permitted(p, stored);
    }

    void companionTick(ServerLevel server) {
        if (DollKind.standard(stored)) {
            return;
        }
        if (!stored.isEmpty()) {
            CompanionEvents.nearby(server, this, stored);
        }
    }

    void interaction(Player player, String event) {
        if (unreadable()
                || !RoleLifecycle.interactive(target())
                || player.level().isClientSide
                || player.isSpectator()) {
            return;
        }
        if (stored.isEmpty()) {
            stored = takeCopy();
        }
        if (DollKind.standard(stored) || !allowed(player)) {
            return;
        }
        boolean changed = Companions.dormant(player, stored);
        Companions.reactivate(player, stored);
        if (changed) {
            setChanged();
            observe();
        }
        Companions.event(player, stored, event);
    }

    void tickHold(Level world) {
        if (!press.holding() || holder == null || !(world instanceof ServerLevel server)) {
            return;
        }
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(holder);
        if (player == null
                || player.level() != server
                || !player.isAlive()
                || player.isSpectator()
                || player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty()
                || server.getGameTime() - pressSeen > HOLD_GRACE) {
            release(server.getGameTime());
        }
    }

    private void release(long tick) {
        press = press.stopping(tick);
        holder = null;
        sync();
    }

    private void sync() {
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    void updateMusic(Level world) {
        Dance next = Music.at(world, worldPosition);
        if (next.beat() == 0) {
            if (clock.beat() == 0 || clock.stop() >= 0) {
                return;
            }
            next = clock.stopping(world.getGameTime());
        }
        if (clock.equals(next)) {
            return;
        }
        clock = next;
        world.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // World-space yaw survives pickup. The music clock keeps running for rejoining.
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
        if (unreadable() || !RoleLifecycle.interactive(target())) {
            return false;
        }
        if (stored.isEmpty()) {
            stored = takeCopy();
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

    // Only send the clocks and optional yaw. Keep the stack on the server.
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (pinned()) {
            tag.putFloat("pin", pinnedYaw);
            if (pinHeight != 1 && level != null && level.getGameTime() - pinStart < 5) {
                tag.putLong("pinStart", pinStart);
                tag.putFloat("pinHeight", pinHeight);
            }
        }
        tag.putLong("start", clock.start());
        tag.putInt("beat", clock.beat());
        tag.putLong("stop", clock.stop());
        tag.putLong("holdStart", press.start());
        tag.putLong("holdStop", press.stop());
        tag.putString("action", action);
        tag.putLong("actionStart", actionStart);
        return tag;
    }

    private Tag unresolved;

    boolean unreadable() {
        return unresolved != null;
    }

    void preserve(ServerLevel level) {
        if (unreadable()) {
            StoredPlush.archive(level, worldPosition, target(), unresolved);
        }
    }

    private ItemStack stored = ItemStack.EMPTY;

    public PlushEntity(BlockPos pos, BlockState state) {
        super(Bapp.TYPE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        observe();
    }

    private void observe() {
        if (level instanceof ServerLevel server
                && !stored.isEmpty()
                && !DollKind.standard(stored)) {
            CompanionLedger.get(server).presence.anchored(server, stored, worldPosition, null);
        }
    }

    void store(ItemStack stack) {
        if (unreadable()) {
            throw new IllegalStateException("Cannot replace unreadable plush");
        }
        stored = stack.copyWithCount(1);
        observe();
        readPin();
        action = Motions.catalogue().wheel().resolve(target(), Motions.selected(stored)).id();
        actionStart = Long.MIN_VALUE;
        setChanged();
        sync();
    }

    ItemStack takeCopy() {
        if (unreadable()) {
            return ItemStack.EMPTY;
        }
        return stored.is(getBlockState().getBlock().asItem())
                ? stored.copyWithCount(1)
                : new ItemStack(getBlockState().getBlock());
    }

    UUID serial() {
        return unreadable() ? StoredPlush.serial(unresolved) : Companions.id(stored);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (unreadable()) {
            tag.put("plush", unresolved.copy());
        } else if (!stored.isEmpty()) {
            tag.put("plush", stored.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pinStart = tag.getLong("pinStart");
        pinHeight = tag.contains("pinHeight") ? tag.getFloat("pinHeight") : 1;
        clock =
                tag.contains("start")
                        ? new Dance(tag.getLong("start"), tag.getInt("beat"), tag.getLong("stop"))
                        : Dance.IDLE;
        press =
                tag.contains("holdStart")
                        ? new Press(tag.getLong("holdStart"), tag.getLong("holdStop"))
                        : Press.IDLE;
        if (tag.contains("plush")) {
            var raw = tag.get("plush");
            stored = StoredPlush.decode(registries, raw, getBlockState().getBlock());
            unresolved = stored.isEmpty() ? raw.copy() : null;
            if (unreadable()) {
                return;
            }
            readPin();
            action = Motions.catalogue().wheel().resolve(target(), Motions.selected(stored)).id();
            actionStart = Long.MIN_VALUE;
        } else {
            pinnedYaw = tag.contains("pin") ? Float.valueOf(tag.getFloat("pin")) : null;
            action = tag.getString("action");
            actionStart = tag.contains("actionStart") ? tag.getLong("actionStart") : Long.MIN_VALUE;
        }
    }
}
