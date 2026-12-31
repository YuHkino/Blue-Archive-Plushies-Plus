package dev.bapp;

import java.io.*;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class SewingMenu extends AbstractContainerMenu {
    static final int OFFHAND = 37;

    boolean canLoadOffhand() {
        return getCarried().isEmpty() && doll().isEmpty() && eligible(getSlot(OFFHAND).getItem());
    }

    static final int PARTNER = 2 * Bapp.MAX_DESIGNS, ADOPT = 3 * Bapp.MAX_DESIGNS;
    static final int CHARGE = ADOPT + 1,
            DISABLE = ADOPT + 2,
            BUFF = ADOPT + 3,
            BATCH = 4 * Bapp.MAX_DESIGNS;

    static int batch(int index, int copies) {
        return copies == 1 ? index * 2 + 1 : BATCH + (copies - 2) * Bapp.MAX_DESIGNS + index;
    }

    private static SewingCosts.Book costs;
    private final SewingCosts.Book prices;

    static final StreamCodec<RegistryFriendlyByteBuf, SewingCosts.Book> CODEC =
            StreamCodec.of(
                    (b, book) -> {
                        b.writeUtf(RoleLifecycle.protocol(), 64);
                        SewingWire.write(b, book);
                    },
                    b -> {
                        if (!RoleLifecycle.protocol().equals(b.readUtf(64))) {
                            throw new IllegalArgumentException("BAPP catalogue mismatch");
                        }
                        return SewingWire.read(b);
                    });

    static MenuProvider provider(Component title, ContainerLevelAccess access) {
        var snapshot = costs;
        return new ExtendedScreenHandlerFactory<SewingCosts.Book>() {
            public Component getDisplayName() {
                return title;
            }

            public SewingCosts.Book getScreenOpeningData(ServerPlayer p) {
                return snapshot;
            }

            public SewingMenu createMenu(int id, Inventory inv, Player p) {
                if (snapshot == null || snapshot != costs) {
                    return null;
                }
                PartnerLife.award(p, "station");
                return new SewingMenu(id, inv, access, snapshot);
            }
        };
    }

    SewingCosts.Cost price(String id) {
        return prices.forId(id);
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(Prices.TYPE, Prices.CODEC);
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> Prices.send(handler.player, costs));
        ServerLifecycleEvents.SERVER_STARTED.register(SewingMenu::reload);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(
                (server, manager, success) -> {
                    if (success) {
                        reload(server);
                        server.getPlayerList().getPlayers().forEach(p -> Prices.send(p, costs));
                    }
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> costs = null);
    }

    private static void reload(MinecraftServer server) {
        try (var reader = server.getResourceManager().openAsReader(Bapp.id("sewing.json"))) {
            costs = validated(reader, costs);
        } catch (IOException invalid) {
            com.mojang.logging.LogUtils.getLogger()
                    .warn("Cannot open sewing.json, keeping previous snapshot", invalid);
        }
    }

    static SewingCosts.Book validated(Reader reader, SewingCosts.Book previous) {
        try {
            var next = SewingCosts.read(reader);
            int entries = 0;
            for (var cost : next.overrides().values()) {
                entries += cost.first().options().size() + cost.second().options().size();
            }
            if (entries > 100000 || next.overrides().size() > Bapp.MAX_DESIGNS) {
                throw new IllegalArgumentException("Sewing snapshot too large");
            }
            return next;
        } catch (IOException | RuntimeException invalid) {
            com.mojang.logging.LogUtils.getLogger()
                    .warn(
                            "Invalid sewing.json, previous snapshot available={}",
                            previous != null,
                            invalid);
            return previous;
        }
    }

    private final ContainerLevelAccess access;
    private final Player owner;
    private final SimpleContainer work = new SimpleContainer(1);

    ItemStack doll() {
        return work.getItem(0);
    }

    boolean eligible(ItemStack stack) {
        return FabricPartners.numbered(stack)
                && RoleLifecycle.interactive(FabricPartners.role(stack))
                && owner.getUUID().equals(CompanionIdentity.read(stack, CompanionIdentity.HOLDER));
    }

    private final ContainerData known = new SimpleContainerData(RoleLifecycle.designs().size());

    SewingMenu(int id, Inventory inventory, SewingCosts.Book snapshot) {
        this(id, inventory, ContainerLevelAccess.NULL, snapshot);
    }

    SewingMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        this(id, inventory, access, costs);
    }

    private SewingMenu(
            int id, Inventory inventory, ContainerLevelAccess access, SewingCosts.Book snapshot) {
        super(Bapp.menu, id);
        prices = snapshot;
        this.access = access;
        owner = inventory.player;
        addDataSlots(known);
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

    private void refresh() {
        if (owner.level().isClientSide) {
            return;
        }
        for (int i = 0; i < known.getCount(); i++) {
            known.set(i, Patterns.known(owner, RoleLifecycle.designs().get(i)) ? 1 : 0);
        }
    }

    int preview = -1;
    StationService servicePreview;

    int transferIndex(String role, SewingCosts.Cost cost) {
        int index = RoleLifecycle.designs().indexOf(role);
        if (index < 0 || prices == null || !price(role).equals(cost)) {
            return -1;
        }
        return owner.isCreative() || learned(index) || Patterns.known(owner, role) ? index : -1;
    }

    boolean learned(int i) {
        return known.get(i) != 0;
    }

    @Override
    public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player p) {
        return p == owner
                && prices != null
                && (p.level().isClientSide || prices == costs)
                && stillValid(access, p, Bapp.STATION);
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

    // Each action encodes both role and intent. A repeated learn packet cannot spend wool.
    @Override
    public boolean clickMenuButton(Player p, int button) {
        var roles = RoleLifecycle.designs();
        if (!getCarried().isEmpty()
                || button < 0
                || p.level().isClientSide
                || p.isSpectator()
                || !p.isAlive()
                || !stillValid(p)) {
            return false;
        }
        if (button == ADOPT) {
            boolean ok = FabricPartners.adopt(p);
            p.displayClientMessage(
                    Component.translatable(
                            Bapp.ID + (ok ? ".album.adoptDone" : ".album.adoptFailed")),
                    true);
            broadcastChanges();
            return ok;
        }
        if (button > ADOPT && button < BATCH) {
            var stack = doll();
            if (!eligible(stack)) {
                return false;
            }
            if (!FabricPartners.canPlace((ServerLevel) p.level(), p, stack)) {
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
                return missing(p);
            }
            work.setChanged();
            broadcastChanges();
            return true;
        }
        int copies = 1;
        if (button >= BATCH) {
            copies = 2 + (button - BATCH) / Bapp.MAX_DESIGNS;
            if (copies > 16) {
                return false;
            }
            button = 2 * ((button - BATCH) % Bapp.MAX_DESIGNS) + 1;
        }
        boolean partner = button >= PARTNER;
        int index = partner ? button - PARTNER : button / 2;
        if (index >= roles.size()) {
            return false;
        }
        String role = roles.get(index);
        var slots = p.getInventory().items;
        if (!partner && button % 2 == 0) {
            if (Patterns.known(p, role) || Patterns.special(role)) {
                return false;
            }
            var paper = slots.stream().filter(s -> s.is(Bapp.PATTERN)).findFirst();
            if (!p.isCreative() && paper.isEmpty()) {
                return missing(p);
            }
            if (!p.isCreative()) {
                paper.orElseThrow().shrink(1);
            }
            Patterns.learn(p, role);
        } else {
            if (!p.isCreative() && !Patterns.known(p, role)) {
                return false;
            }
            var result = new ItemStack(Bapp.PLUSHIES.get(role));
            if (partner) {
                int free = p.getInventory().getFreeSlot();
                if (free < 0) {
                    p.displayClientMessage(
                            Component.translatable(Bapp.ID + ".album.adoptFailed"), true);
                    return false;
                }
                var payment = p.isCreative() ? new int[slots.size()] : price(role).allocate(slots);
                if (payment == null) {
                    return missing(p);
                }
                var enrolled = FabricPartners.enroll(p, result, true);
                if (enrolled.isEmpty()) {
                    return false;
                }
                for (int i = 0; i < payment.length; i++) {
                    if (payment[i] > 0) {
                        slots.get(i).shrink(payment[i]);
                    }
                }
                p.getInventory().setItem(free, enrolled);
            } else {
                if (copies > 1) {
                    int space = 0;
                    for (var s : slots) {
                        if (s.isEmpty()) {
                            space += result.getMaxStackSize();
                        } else if (ItemStack.isSameItemSameComponents(s, result)) {
                            space += s.getMaxStackSize() - s.getCount();
                        }
                    }
                    if (space < copies) {
                        p.displayClientMessage(PartnerCommands.text("fabric.space"), true);
                        return false;
                    }
                    result.setCount(copies);
                }
                if (!p.isCreative() && !price(role).pay(slots, true, copies)) {
                    return missing(p);
                }
                PartnerLife.award(p, "sewn");
                Patterns.collect(p, result);
                p.getInventory().placeItemBackInInventory(result);
            }
        }
        p.getInventory().setChanged();
        broadcastChanges();
        return true;
    }

    private boolean missing(Player p) {
        p.displayClientMessage(Component.translatable(Bapp.ID + ".sew.missing"), true);
        return false;
    }
}
