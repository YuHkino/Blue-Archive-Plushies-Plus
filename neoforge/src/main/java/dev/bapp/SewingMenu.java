package dev.bapp;

import java.util.*;
import dev.bapp.SewingRecipes.Kind;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

/** A private work slot per viewer. The server checks every cost before changing any stack. */
public final class SewingMenu extends AbstractContainerMenu {
    public static final int CHARGE=0, DISABLE=1, LEARN=1000, MAKE=2000, INSTALL=3000;
    public static final int WORK_X=29, WORK_Y=46, INV_X=56, INV_Y=139;
    public final List<String> designs = List.copyOf(Bapp.PLUSHIES.keySet());
    public final List<HeldBuffs.Buff> effects = HeldBuffs.choices();
    private final SimpleContainer work = new SimpleContainer(1);
    private final SimpleContainerData flags = new SimpleContainerData(designs.size());
    private final ContainerLevelAccess access;
    private final Player owner;
    private final CostSync prices;
    public boolean currentPrices() { return prices==null || prices==CostSync.current(); }
    public SewingCosts.Book priceBook() { return prices==null?CostSync.clientBook():prices.book(); }
    public SewingCosts.Cost cost(int index) {
        return priceBook().forId(designs.get(index));
    }
    // Local UI state only. Never used for server authorization or material payment.
    private SewingRecipes.Selection preview;
    public void preview(SewingRecipes.Selection selection) { preview=selection; }
    public SewingRecipes.Selection takePreview() {
        var selection=preview;
        preview=null;
        return selection;
    }

    public SewingMenu(int id, Inventory inv) { this(id,inv,ContainerLevelAccess.NULL); }

    public SewingMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(Bapp.SEWING.get(),id);
        this.access = access;
        owner = inv.player;
        prices=owner.level().isClientSide?null:CostSync.current();
        addSlot(new Slot(work,0,WORK_X,WORK_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof PlushItem; }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int row=0; row<3; row++) for (int col=0; col<9; col++)
            addSlot(new Slot(inv,9+row*9+col,INV_X+18*col,INV_Y+18*row));
        for (int col=0; col<9; col++) addSlot(new Slot(inv,col,INV_X+18*col,INV_Y+58));
        addDataSlots(flags);
        if (!owner.level().isClientSide) syncPatterns();
    }

    public ItemStack doll() { return work.getItem(0); }
    public boolean known(int index) { return flags.get(index)!=0; }
    public boolean special(int index) { return HeldBuffs.variants().containsKey(designs.get(index)); }

    private void syncPatterns() {
        for (int i=0;i<designs.size();i++)
            flags.set(i,owner.isCreative() || Patterns.known(owner,designs.get(i)) ? 1 : 0);
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && stillValid(access,player,Bapp.STATION.get());
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index==0 ? !moveItemStackTo(stack,1,37,true) : !moveItemStackTo(stack,0,1,false))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide && !doll().isEmpty()) {
            var stack = work.removeItemNoUpdate(0);
            if (player.isAlive() && !(player instanceof net.minecraft.server.level.ServerPlayer server && server.hasDisconnected()))
                player.getInventory().placeItemBackInInventory(stack);
            else player.drop(stack,false);
        }
    }

    @Override public boolean clickMenuButton(Player player,int action) {
        if (!currentPrices() || player.level().isClientSide || access==ContainerLevelAccess.NULL || !stillValid(player)
                || !player.isAlive() || player.isSpectator() || !getCarried().isEmpty()) return false;
        if (!perform(action)) return false;
        owner.getInventory().setChanged();
        work.setChanged();
        syncPatterns();
        broadcastChanges();
        access.execute((level,pos) -> level.playSound(null,pos,SoundEvents.UI_LOOM_TAKE_RESULT,
                SoundSource.BLOCKS,.65f,1.1f));
        return true;
    }

    private boolean perform(int action) {
        var stack = doll();
        if(!ServiceDesk.permitted(owner,stack)) return false;
        if (stack.isEmpty()) {
            boolean learn = action>=LEARN && action<MAKE;
            if (!learn && (action<MAKE || action>=INSTALL)) return false;
            int index = action-(learn ? LEARN : MAKE);
            if (index>=designs.size()) return false;
            String id = designs.get(index);
            boolean available = owner.isCreative() || Patterns.known(owner,id);
            if (learn) {
                if (available || special(index)) return false;
                if (!pay(0,Bapp.PATTERN.get(),1)) return false;
                Patterns.learn(owner,id);
            } else {
                if (!available) return false;
                if (!owner.isCreative() && !cost(index).pay(owner.getInventory().items,true)) return missing();
                work.setItem(0,new ItemStack(Bapp.PLUSHIES.get(id).get()));
                Companions.sewn(owner,doll());
            }
            return true;
        }
        if (!(stack.getItem() instanceof PlushItem) || stack.getCount()!=1) return false;
        if (action==CHARGE) {
            if (Rescue.charged(stack)) return false;
            if (owner.isCreative()) return Rescue.charge(owner,stack,new ItemStack(Items.TOTEM_OF_UNDYING));
            for (var fuel : owner.getInventory().items)
                if (fuel.is(Items.TOTEM_OF_UNDYING)) return Rescue.charge(owner,stack,fuel);
            return missing();
        }
        if (action==DISABLE) {
            if (HeldBuffs.forStack(stack)==null) return false;
            HeldBuffs.select(stack,null);
            return true;
        }
        int index = action-INSTALL;
        if (index<0 || index>=effects.size()) return false;
        var effect = effects.get(index);
        if (effect.equals(HeldBuffs.forStack(stack))) return false;
        if (!HeldBuffs.unlocked(stack) && !materials(Kind.UPGRADE,true)) return false;
        HeldBuffs.select(stack,effect);
        Companions.event(owner,stack,"buff");
        return true;
    }

    private boolean missing() {
        owner.displayClientMessage(Component.translatable(Bapp.ID+".sew.missing"),true);
        return false;
    }

    // Null material accepts any combination of wool colors. Allocate before consuming.
    private boolean pay(int string, Item material, int count) {
        return materials(string,material,count,true) || missing();
    }

    public int materialCount(Item item) {
        int count=0;
        for (var stack:owner.getInventory().items) if (stack.is(item)) count+=stack.getCount();
        return count;
    }

    public boolean canPay(int action) {
        if (action==CHARGE) return materials(Kind.CHARGE,false);
        if (action>=INSTALL) return HeldBuffs.unlocked(doll()) || materials(Kind.UPGRADE,false);
        if (action>=MAKE) return action-MAKE<designs.size() && (owner.isCreative() || cost(action-MAKE).pay(owner.getInventory().items,false));
        return materials(0,Bapp.PATTERN.get(),1,false);
    }

    private boolean materials(Kind kind, boolean consume) {
        return materials(kind.stringCount,kind.material(),kind.materialCount,consume) || (consume && missing());
    }

    private boolean materials(int string, Item material, int count, boolean consume) {
        if (owner.isCreative()) return true;
        var items = owner.getInventory().items;
        int[] cost = new int[items.size()];
        for (int i=0;i<cost.length;i++) {
            ItemStack s = items.get(i);
            if (s.is(Items.STRING)) {
                cost[i] = Math.min(string,s.getCount());
                string -= cost[i];
            } else if (material==null ? s.is(ItemTags.WOOL) : s.is(material)) {
                cost[i] = Math.min(count,s.getCount());
                count -= cost[i];
            }
        }
        if (string+count>0) return false;
        if (consume) for (int i=0;i<cost.length;i++) if (cost[i]>0) items.get(i).shrink(cost[i]);
        return true;
    }
}
