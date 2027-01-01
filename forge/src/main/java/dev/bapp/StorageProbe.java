package dev.bapp;

import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** Read one level without extraction. Callers decide whether to recurse or veto payment. */
final class StorageProbe {
    private static final int MAX_SLOTS = 2048;
    private final Predicate<ItemStack> match;
    private boolean incomplete;

    StorageProbe(Predicate<ItemStack> match) {
        this.match = match;
    }

    boolean incomplete() {
        return incomplete;
    }

    ItemStack item(ItemStack stack) {
        try {
            var box = stack.get(DataComponents.CONTAINER);
            if (box != null) {
                for (var child : box.nonEmptyItems()) {
                    if (match.test(child)) {
                        return child;
                    }
                }
            }
            var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (bundle != null) {
                for (var child : bundle.items()) {
                    if (!child.isEmpty() && match.test(child)) {
                        return child;
                    }
                }
            }
            var handler =
                    stack.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
            if (handler != null) {
                int size = handler.getSlots();
                if (size < 0 || size > MAX_SLOTS) {
                    incomplete = true;
                    return ItemStack.EMPTY;
                }
                for (int slot = 0; slot < size; slot++) {
                    var child = handler.getStackInSlot(slot);
                    if (!child.isEmpty() && match.test(child)) {
                        return child;
                    }
                }
            }
        } catch (RuntimeException unreadable) {
            incomplete = true;
        }
        return ItemStack.EMPTY;
    }
}
