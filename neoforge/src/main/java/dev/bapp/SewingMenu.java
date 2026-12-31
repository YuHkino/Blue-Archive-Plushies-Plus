package dev.bapp;

import dev.bapp.SewingRecipes.Kind;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

/** A private work slot per viewer. The server checks every cost before changing any stack. */
public final class SewingMenu extends AbstractContainerMenu {
    public static final int CHARGE = 0, DISABLE = 1, LEARN = 1000, MAKE = 2000, INSTALL = 3000;
    // Separate button ranges: old MAKE is one standard; partner cannot encode a batch.
    public static final int PARTNER = 4000, BATCH = 5000;

    public static int production(int design, int copies, boolean partner) {
        if (design < 0
                || design >= Bapp.MAX_DESIGNS
                || copies < 1
                || copies > 16
                || partner && copies != 1) {
            return -1;
        }
        return (partner ? PARTNER : copies == 1 ? MAKE : BATCH + (copies - 2) * Bapp.MAX_DESIGNS)
                + design;
    }

    public static final int WORK_X = SewingGrid.WORK_X,
            WORK_Y = SewingGrid.WORK_Y,
            INV_X = SewingGrid.INV_X,
            INV_Y = SewingGrid.INV_Y;
    public final List<String> designs = RoleLifecycle.designs();
    public final List<HeldBuffs.Buff> effects = HeldBuffs.choices();
    private final SimpleContainer work = new SimpleContainer(1);
    private final SimpleContainerData flags = new SimpleContainerData(designs.size());
    private final ContainerLevelAccess access;
    private final Player owner;
    private final CostSync prices;

    public boolean currentPrices() {
        return prices == null || prices == CostSync.current();
    }

    public SewingCosts.Book priceBook() {
        return prices == null ? CostSync.clientBook() : prices.book();
    }

    public SewingCosts.Cost cost(int index) {
        return priceBook().forId(designs.get(index));
    }

    // Local UI state only. Never used for server authorization or material payment.
    private SewingRecipes.Selection preview;

    public void preview(SewingRecipes.Selection selection) {
        preview = selection;
    }

    public SewingRecipes.Selection takePreview() {
        var selection = preview;
        preview = null;
        return selection;
    }

    public SewingMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL);
    }

    public SewingMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(Bapp.SEWING.get(), id);
        this.access = access;
        owner = inv.player;
        prices = owner.level().isClientSide ? null : CostSync.current();
        addSlot(
                new Slot(work, 0, WORK_X, WORK_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return DollKind.upgradeable(stack);
                    }

                    @Override
                    public int getMaxStackSize() {
                        return 16;
                    }
                });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + row * 9 + col, INV_X + 18 * col, INV_Y + 18 * row));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + 18 * col, INV_Y + 58));
        }
        addDataSlots(flags);
        if (!owner.level().isClientSide) {
            syncPatterns();
        }
    }

    public ItemStack doll() {
        return work.getItem(0);
    }

    public boolean known(int index) {
        return flags.get(index) != 0;
    }

    public boolean special(int index) {
        return VariantUnlocks.special(designs.get(index));
    }

    private void syncPatterns() {
        for (int i = 0; i < designs.size(); i++) {
            flags.set(i, owner.isCreative() || Patterns.known(owner, designs.get(i)) ? 1 : 0);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && stillValid(access, player, Bapp.STATION.get());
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
        if (index != 0 && (!doll().isEmpty() || !DollKind.upgradeable(stack))) {
            return ItemStack.EMPTY;
        }
        if (index == 0
                ? !moveItemStackTo(stack, 1, 37, true)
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

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (!currentPrices()
                || player.level().isClientSide
                || access == ContainerLevelAccess.NULL
                || !stillValid(player)
                || !player.isAlive()
                || player.isSpectator()
                || !getCarried().isEmpty()) {
            return false;
        }
        if (!perform(action)) {
            return false;
        }
        owner.getInventory().setChanged();
        work.setChanged();
        syncPatterns();
        broadcastChanges();
        access.execute(
                (level, pos) ->
                        level.playSound(
                                null,
                                pos,
                                SoundEvents.UI_LOOM_TAKE_RESULT,
                                SoundSource.BLOCKS,
                                .65f,
                                1.1f));
        return true;
    }

    private boolean produce(int action, boolean consume) {
        boolean partner = action >= PARTNER && action < BATCH;
        if (partner && !CompanionEvents.registrationAllowed()) {
            return false;
        }
        int copies = action >= BATCH ? 2 + (action - BATCH) / Bapp.MAX_DESIGNS : 1;
        int index =
                action >= BATCH
                        ? (action - BATCH) % Bapp.MAX_DESIGNS
                        : action - (partner ? PARTNER : MAKE);
        if (index < 0 || index >= designs.size() || copies > 16 || !doll().isEmpty()) {
            return false;
        }
        String id = designs.get(index);
        if (!owner.isCreative() && !(consume ? Patterns.known(owner, id) : known(index))) {
            return false;
        }
        if (!owner.isCreative() && !cost(index).pay(owner.getInventory().items, consume, copies)) {
            return consume && missing();
        }
        if (consume) {
            var result = new ItemStack(Bapp.PLUSHIES.get(id).get(), copies);
            work.setItem(0, result);
            if (partner) {
                Companions.sewn(owner, result);
            } else {
                Companions.collected(owner, id);
                Companions.award(owner, "sewn");
            }
        }
        return true;
    }

    private boolean perform(int action) {
        var stack = doll();
        if (!ServiceDesk.permitted(owner, stack)) {
            return false;
        }
        if (stack.isEmpty()) {
            if (action >= MAKE) {
                return produce(action, true);
            }
            int index = action - LEARN;
            if (action < LEARN || index >= designs.size() || special(index) || owner.isCreative()) {
                return false;
            }
            String id = designs.get(index);
            if (Patterns.known(owner, id) || !pay(0, Bapp.PATTERN.get(), 1)) {
                return false;
            }
            Patterns.learn(owner, id);
            return true;
        }
        if (!DollKind.upgradeable(stack) || stack.getCount() != 1) {
            return false;
        }
        if (action == CHARGE) {
            if (Rescue.charged(stack)) {
                return false;
            }
            if (owner.isCreative()) {
                return Rescue.charge(owner, stack, new ItemStack(Items.TOTEM_OF_UNDYING));
            }
            for (var fuel : owner.getInventory().items) {
                if (fuel.is(Items.TOTEM_OF_UNDYING)) {
                    return Rescue.charge(owner, stack, fuel);
                }
            }
            return missing();
        }
        if (action == DISABLE) {
            if (HeldBuffs.forStack(stack) == null) {
                return false;
            }
            HeldBuffs.select(stack, null);
            return true;
        }
        int index = action - INSTALL;
        if (index < 0 || index >= effects.size()) {
            return false;
        }
        var effect = effects.get(index);
        if (effect.equals(HeldBuffs.forStack(stack))) {
            return false;
        }
        if (!HeldBuffs.unlocked(stack) && !materials(Kind.UPGRADE, true)) {
            return false;
        }
        HeldBuffs.select(stack, effect);
        Companions.event(owner, stack, "buff");
        return true;
    }

    private boolean missing() {
        owner.displayClientMessage(Component.translatable(Bapp.ID + ".sew.missing"), true);
        return false;
    }

    // Null material accepts any combination of wool colors. Allocate before consuming.
    private boolean pay(int string, Item material, int count) {
        return materials(string, material, count, true) || missing();
    }

    public int materialCount(Item item) {
        int count = 0;
        for (var stack : owner.getInventory().items) {
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public boolean canPay(int action) {
        if (action == CHARGE) {
            return materials(Kind.CHARGE, false);
        }
        if (action >= PARTNER || action >= MAKE && action < INSTALL) {
            return produce(action, false);
        }
        if (action >= INSTALL) {
            return HeldBuffs.unlocked(doll()) || materials(Kind.UPGRADE, false);
        }
        return materials(0, Bapp.PATTERN.get(), 1, false);
    }

    private boolean materials(Kind kind, boolean consume) {
        return materials(kind.stringCount, kind.material(), kind.materialCount, consume)
                || (consume && missing());
    }

    private boolean materials(int string, Item material, int count, boolean consume) {
        if (owner.isCreative()) {
            return true;
        }
        var items = owner.getInventory().items;
        int[] cost = new int[items.size()];
        for (int i = 0; i < cost.length; i++) {
            ItemStack s = items.get(i);
            if (s.is(Items.STRING)) {
                cost[i] = Math.min(string, s.getCount());
                string -= cost[i];
            } else if (material == null ? s.is(ItemTags.WOOL) : s.is(material)) {
                cost[i] = Math.min(count, s.getCount());
                count -= cost[i];
            }
        }
        if (string + count > 0) {
            return false;
        }
        if (consume) {
            for (int i = 0; i < cost.length; i++) {
                if (cost[i] > 0) {
                    items.get(i).shrink(cost[i]);
                }
            }
        }
        return true;
    }
}
