package dev.bapp;

import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** One read-only, bounded traversal. No extraction/simulation, insertion, forced chunk or network enumeration. */
final class StorageProbe {
    private static final int MAX_DEPTH=3, MAX_SLOTS=2048, BUDGET=16384;
    private final Predicate<ItemStack> match;
    private int remaining=BUDGET;
    private boolean incomplete;

    StorageProbe(Predicate<ItemStack> match) { this.match=match; }
    boolean incomplete() { return incomplete; }
    boolean exhausted() { return remaining<=0; }

    ItemStack read(Supplier<ItemStack> access) {
        if(exhausted()) { incomplete=true; return ItemStack.EMPTY; }
        try { return access.get(); }
        catch(RuntimeException brokenAdapter) {
            incomplete=true;
            return ItemStack.EMPTY;
        }
    }

    ItemStack item(ItemStack stack) { return read(()->item(stack,0)); }

    private ItemStack item(ItemStack stack,int depth) {
        if(--remaining<0) { incomplete=true; return ItemStack.EMPTY; }
        if(stack.isEmpty()) return ItemStack.EMPTY;
        if(match.test(stack)) return stack;
        var box=stack.get(DataComponents.CONTAINER);
        var bundle=stack.get(DataComponents.BUNDLE_CONTENTS);
        if(box!=null || bundle!=null) {
            if(depth>=MAX_DEPTH) { incomplete=true; return ItemStack.EMPTY; }
            if(box!=null) for(var child:box.nonEmptyItems()) {
                var found=item(child,depth+1);
                if(!found.isEmpty() || exhausted()) return found;
            }
            if(bundle!=null) for(var child:bundle.items()) {
                var found=item(child,depth+1);
                if(!found.isEmpty() || exhausted()) return found;
            }
        } else if(!(stack.getItem() instanceof PlushItem)) {
            return handler(stack.getCapability(Capabilities.ItemHandler.ITEM),depth+1);
        }
        return ItemStack.EMPTY;
    }

    private int limit(int slots) {
        if(slots<0 || slots>MAX_SLOTS || slots>remaining) incomplete=true;
        return Math.min(slots,Math.min(MAX_SLOTS,remaining));
    }

    ItemStack container(Container container) {
        return read(()->{
            int count=limit(container.getContainerSize());
            for(int i=0;i<count && !exhausted();i++) {
                var found=item(container.getItem(i),0);
                if(!found.isEmpty()) return found;
            }
            return ItemStack.EMPTY;
        });
    }

    ItemStack handler(IItemHandler handler,int depth) {
        if(handler==null) return ItemStack.EMPTY;
        if(depth>MAX_DEPTH) { incomplete=true; return ItemStack.EMPTY; }
        return read(()->{
            int count=limit(handler.getSlots());
            for(int i=0;i<count && !exhausted();i++) {
                var found=item(handler.getStackInSlot(i),depth);
                if(!found.isEmpty()) return found;
            }
            return ItemStack.EMPTY;
        });
    }

    ItemStack block(BlockEntity block) {
        if(block==null || block.getLevel()==null) return ItemStack.EMPTY;
        return read(()->handler(block.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                block.getBlockPos(),block.getBlockState(),block,null),0));
    }

    ItemStack entity(Entity entity) {
        return read(()->handler(entity.getCapability(Capabilities.ItemHandler.ENTITY),0));
    }
}
