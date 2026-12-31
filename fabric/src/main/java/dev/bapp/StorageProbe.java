package dev.bapp;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

// SewingCosts only needs to reject a payment as soon as the first child is found.
final class StorageProbe {
    private final Predicate<ItemStack> match;

    StorageProbe(Predicate<ItemStack> match) {
        this.match = match;
    }

    Optional<ItemStack> item(ItemStack root) {
        if (match.test(root)) {
            return Optional.of(root);
        }
        var container = root.get(DataComponents.CONTAINER);
        if (container != null) {
            for (var stack : container.nonEmptyItems()) {
                if (match.test(stack)) {
                    return Optional.of(stack);
                }
            }
        }
        var bundle = root.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            for (var stack : bundle.items()) {
                if (match.test(stack)) {
                    return Optional.of(stack);
                }
            }
        }
        return Optional.empty();
    }

    boolean incomplete() {
        return false;
    }
}
