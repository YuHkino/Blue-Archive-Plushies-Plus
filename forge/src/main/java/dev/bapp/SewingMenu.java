package dev.bapp;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

public final class SewingMenu extends AbstractContainerMenu {
    private static final int MAX_SNAPSHOT_BYTES = 32600;
    static final int MAX_COPIES = 16;

    private record Prices(SewingCosts.Book book, byte[] bytes) {}

    private static Prices current;
    private final Player owner;
    private final ContainerLevelAccess access;
    final SewingCosts.Book prices;
    private final ContainerData learned = new SimpleContainerData(RoleLifecycle.designs().size());

    static void register() {
        var events = MinecraftForge.EVENT_BUS;
        events.addListener((ServerStartedEvent event) -> reload(event.getServer()));
        events.addListener((ServerStoppedEvent event) -> current = null);
        events.addListener(
                (OnDatapackSyncEvent event) -> {
                    if (event.getPlayer() == null) {
                        reload(event.getPlayerList().getServer());
                    }
                });
    }

    static byte[] snapshot() {
        return current == null ? null : current.bytes();
    }

    static void reload(MinecraftServer server) {
        var id = ResourceLocation.fromNamespaceAndPath(Bapp.ID, "sewing.json");
        var buffer =
                new RegistryFriendlyByteBuf(
                        Unpooled.buffer(256, MAX_SNAPSHOT_BYTES), server.registryAccess());
        try (var reader = server.getResourceManager().openAsReader(id)) {
            var book = SewingCosts.read(reader);
            if (book.overrides().size() > Bapp.MAX_DESIGNS) {
                throw new IllegalArgumentException("Too many price overrides");
            }
            buffer.writeUtf(RoleLifecycle.protocol(), 64);
            SewingWire.write(buffer, book);
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            current = new Prices(book, bytes);
        } catch (Exception invalid) {
            LogUtils.getLogger()
                    .error("Invalid sewing.json, retaining previous prices if present", invalid);
        } finally {
            buffer.release();
        }
    }

    static SewingMenu client(int id, Inventory inventory, FriendlyByteBuf data) {
        var buffer = new RegistryFriendlyByteBuf(data, inventory.player.registryAccess());
        if (!RoleLifecycle.protocol().equals(buffer.readUtf(64))) {
            throw new IllegalArgumentException("Sewing catalogue mismatch");
        }
        var book = SewingWire.read(buffer);
        if (buffer.isReadable()) {
            throw new IllegalArgumentException("Trailing sewing data");
        }
        return new SewingMenu(id, inventory, ContainerLevelAccess.NULL, book);
    }

    SewingMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        this(id, inventory, access, current.book());
    }

    private SewingMenu(
            int id, Inventory inventory, ContainerLevelAccess access, SewingCosts.Book book) {
        super(Bapp.MENU.get(), id);
        owner = inventory.player;
        this.access = access;
        prices = book;
        addDataSlots(learned);
        // Reserve index zero for the companion work slot without accepting or storing items.
        addSlot(
                new Slot(new SimpleContainer(1), 0, SewingGrid.WORK_X, SewingGrid.WORK_Y) {
                    @Override
                    public boolean isActive() {
                        return false;
                    }

                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
        for (int i = 0; i < 36; i++) {
            addSlot(
                    new Slot(
                            inventory,
                            (i + 9) % 36,
                            SewingGrid.INV_X + i % 9 * 18,
                            SewingGrid.INV_Y + i / 9 * 18 + (i >= 27 ? 4 : 0)));
        }
        addSlot(new Slot(inventory, 40, 21, 151));
        refresh();
    }

    boolean known(int index) {
        return owner.isCreative() || learned.get(index) != 0;
    }

    private void refresh() {
        if (owner.level().isClientSide) {
            return;
        }
        for (int i = 0; i < learned.getCount(); i++) {
            learned.set(i, Patterns.known(owner, RoleLifecycle.designs().get(i)) ? 1 : 0);
        }
    }

    @Override
    public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner
                && (player.level().isClientSide || current != null && prices == current.book())
                && stillValid(access, player, Bapp.STATION.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index <= 0 || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        var slot = getSlot(index);
        var stack = slot.getItem();
        var original = stack.copy();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        boolean moved =
                index <= 27
                        ? moveItemStackTo(stack, 28, 37, false)
                        : moveItemStackTo(stack, 1, 28, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    // Each design owns one learn code and sixteen make codes.
    static int button(int index, int copies) {
        return index * (MAX_COPIES + 1) + copies;
    }

    @Override
    public boolean clickMenuButton(Player player, int code) {
        if (code < 0
                || player.level().isClientSide
                || player.isSpectator()
                || !player.isAlive()
                || !stillValid(player)) {
            return false;
        }
        int index = code / (MAX_COPIES + 1);
        int copies = code % (MAX_COPIES + 1);
        if (index >= RoleLifecycle.designs().size()) {
            return false;
        }
        String role = RoleLifecycle.designs().get(index);
        if (!RoleLifecycle.active(role)) {
            return false;
        }
        boolean success = copies == 0 ? learn(role) : sew(role, copies);
        if (success) {
            owner.getInventory().setChanged();
            broadcastChanges();
        }
        return success;
    }

    private boolean learn(String role) {
        if (Patterns.known(owner, role) || VariantUnlocks.special(role)) {
            return false;
        }
        if (!owner.isCreative()) {
            var paper =
                    owner.getInventory().items.stream()
                            .filter(s -> s.is(Bapp.PATTERN.get()))
                            .findFirst();
            if (paper.isEmpty()) {
                return missing();
            }
            paper.get().shrink(1);
        }
        Patterns.learn(owner, role);
        return true;
    }

    private boolean sew(String role, int copies) {
        if (!owner.isCreative() && !Patterns.known(owner, role)) {
            return false;
        }
        var result = new ItemStack(Bapp.PLUSHIES.get(role).get(), copies);
        var items = owner.getInventory().items;
        int space = 0;
        for (var stack : items) {
            if (stack.isEmpty()) {
                space += result.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(stack, result)) {
                space += stack.getMaxStackSize() - stack.getCount();
            }
            if (space >= copies) {
                break;
            }
        }
        if (space < copies) {
            owner.displayClientMessage(Component.translatable(Bapp.ID + ".sew.space"), true);
            return false;
        }
        if (!owner.isCreative() && !prices.forId(role).pay(items, true, copies)) {
            return missing();
        }
        Patterns.collect(owner, role);
        owner.getInventory().placeItemBackInInventory(result);
        return true;
    }

    private boolean missing() {
        owner.displayClientMessage(Component.translatable(Bapp.ID + ".sew.missing"), true);
        return false;
    }
}
