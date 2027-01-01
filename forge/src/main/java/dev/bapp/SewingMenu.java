package dev.bapp;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

public final class SewingMenu extends AbstractContainerMenu {
    static final int MAX_SNAPSHOT_BYTES = 32600;
    static final int MAX_COPIES = 16;

    private record Prices(SewingCosts.Book book, byte[] bytes) {}

    private static Prices current;
    static final int OFFHAND = 37;
    static final int PARTNER = (MAX_COPIES + 1) * Bapp.MAX_DESIGNS;
    static final int ADOPT = PARTNER + Bapp.MAX_DESIGNS,
            CHARGE = ADOPT + 1,
            DISABLE = ADOPT + 2,
            BUFF = ADOPT + 3;
    private final SimpleContainer work = new SimpleContainer(1);
    private final DataSlot registration = DataSlot.standalone();

    boolean registration() {
        return registration.get() != 0;
    }

    private final Player owner;

    boolean canLoadOffhand() {
        return getCarried().isEmpty() && doll().isEmpty() && eligible(getSlot(OFFHAND).getItem());
    }

    ItemStack doll() {
        return work.getItem(0);
    }

    boolean eligible(ItemStack stack) {
        return Partners.numbered(stack)
                && RoleLifecycle.interactive(Partners.role(stack))
                && owner.getUUID().equals(CompanionIdentity.read(stack, CompanionIdentity.HOLDER));
    }

    private final ContainerLevelAccess access;
    final SewingCosts.Book prices;
    int preview = -1;
    StationService servicePreview;

    int transferIndex(String role, SewingCosts.Cost cost) {
        int index = RoleLifecycle.designs().indexOf(role);
        return index >= 0 && known(index) && prices.forId(role).equals(cost) ? index : -1;
    }

    private final ContainerData learned = new SimpleContainerData(RoleLifecycle.designs().size());

    static void register() {
        var events = MinecraftForge.EVENT_BUS;
        events.addListener(
                (net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> {
                    if (event.getEntity() instanceof ServerPlayer p) syncPrices(p);
                });
        events.addListener((ServerStartedEvent event) -> reload(event.getServer()));
        events.addListener((ServerStoppedEvent event) -> current = null);
        events.addListener(
                (OnDatapackSyncEvent event) -> {
                    if (event.getPlayer() == null) {
                        reload(event.getPlayerList().getServer());
                        event.getPlayerList().getPlayers().forEach(SewingMenu::syncPrices);
                    }
                });
    }

    private static void syncPrices(ServerPlayer p) {
        if (current != null && p.connection != null) {
            TabletNetwork.send(p, new TabletNetwork.PriceUpdate(current.bytes()));
        }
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
        return new SewingMenu(
                id,
                inventory,
                ContainerLevelAccess.NULL,
                readPrices(data, inventory.player.registryAccess()));
    }

    static SewingCosts.Book readPrices(
            FriendlyByteBuf data, net.minecraft.core.RegistryAccess registries) {
        var buffer = new RegistryFriendlyByteBuf(data, registries);
        if (!RoleLifecycle.protocol().equals(buffer.readUtf(64))) {
            throw new IllegalArgumentException("Sewing catalogue mismatch");
        }
        var book = SewingWire.read(buffer);
        if (buffer.isReadable()) {
            throw new IllegalArgumentException("Trailing sewing data");
        }
        return book;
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
        addDataSlot(registration);
        if (!owner.level().isClientSide) {
            registration.set(PartnerSettings.registration() ? 1 : 0);
        }
        addSlot(
                new Slot(work, 0, SewingGrid.WORK_X, SewingGrid.WORK_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return eligible(stack);
                    }

                    @Override
                    public int getMaxStackSize() {
                        return 1;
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
        if (index < 0 || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        var slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index != 0 && (!doll().isEmpty() || !getSlot(0).mayPlace(stack))) {
            return ItemStack.EMPTY;
        }
        if (index == 0
                ? !moveItemStackTo(stack, 1, OFFHAND, true)
                : !moveItemStackTo(stack, 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide && !doll().isEmpty()) {
            var stack = work.removeItemNoUpdate(0);
            if (player.isAlive()
                    && !(player instanceof ServerPlayer server && server.hasDisconnected())) {
                player.getInventory().placeItemBackInInventory(stack);
            } else {
                player.drop(stack, false);
            }
        }
    }

    // Each design owns one learn code and sixteen make codes.
    static int button(int index, int copies) {
        return index * (MAX_COPIES + 1) + copies;
    }

    @Override
    public boolean clickMenuButton(Player player, int code) {
        if (!getCarried().isEmpty()
                || code < 0
                || player.level().isClientSide
                || player.isSpectator()
                || !player.isAlive()
                || !stillValid(player)) {
            return false;
        }
        if (code >= ADOPT) {
            return service(player, code);
        }
        if (code >= PARTNER) {
            int selected = code - PARTNER;
            if (selected >= RoleLifecycle.designs().size()) {
                return false;
            }
            String id = RoleLifecycle.designs().get(selected);
            if (!RoleLifecycle.active(id) || !PartnerSettings.registration()) {
                return false;
            }
            return sew(id, 1, true);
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
        boolean success = copies == 0 ? learn(role) : sew(role, copies, false);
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

    private boolean sew(String role, int copies, boolean partner) {
        if (!owner.isCreative() && !Patterns.known(owner, role)) {
            return false;
        }
        var result = new ItemStack(Bapp.PLUSHIES.get(role).get(), copies);
        var items = owner.getInventory().items;
        if (partner) {
            int free = owner.getInventory().getFreeSlot();
            if (free < 0) {
                owner.displayClientMessage(Component.translatable(Bapp.ID + ".sew.space"), true);
                return false;
            }
            var payment =
                    owner.isCreative() ? new int[items.size()] : prices.forId(role).allocate(items);
            if (payment == null) {
                return missing();
            }
            var enrolled = Partners.enroll(owner, result, true);
            if (enrolled.isEmpty()) {
                return false;
            }
            for (int i = 0; i < payment.length; i++) {
                if (payment[i] > 0) {
                    items.get(i).shrink(payment[i]);
                }
            }
            owner.getInventory().setItem(free, enrolled);
            owner.getInventory().setChanged();
            broadcastChanges();
            return true;
        }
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

    private boolean service(Player p, int button) {
        if (button == ADOPT) {
            boolean ok = Partners.adopt(p);
            p.displayClientMessage(
                    Component.translatable(
                            Bapp.ID + (ok ? ".album.adoptDone" : ".album.adoptFailed")),
                    true);
            broadcastChanges();
            return ok;
        }
        if (button > ADOPT && button < BUFF + PartnerBuffs.choices.size()) {
            var stack = doll();
            if (!eligible(stack)) {
                return false;
            }
            if (!Partners.canPlace((ServerLevel) p.level(), p, stack)) {
                return false;
            }
            boolean ok;
            if (button == CHARGE) {
                var fuel =
                        p.isCreative()
                                ? new ItemStack(Items.TOTEM_OF_UNDYING)
                                : p.getInventory().items.stream()
                                        .filter(s -> s.is(Items.TOTEM_OF_UNDYING))
                                        .findFirst()
                                        .orElse(ItemStack.EMPTY);
                ok = PartnerRescue.charge(p, stack, fuel);
            } else {
                if (button >= BUFF + PartnerBuffs.choices.size()) {
                    return false;
                }
                String key =
                        button == DISABLE
                                ? "off"
                                : List.copyOf(PartnerBuffs.choices.keySet()).get(button - BUFF);
                ok = PartnerBuffs.install(p, stack, key);
            }
            if (!ok) {
                return missing();
            }
            work.setChanged();
            broadcastChanges();
            return true;
        }
        return false;
    }
}
