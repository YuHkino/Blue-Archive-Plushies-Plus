package dev.bapp;

import net.minecraft.world.item.ItemStack;

/** Read-only design previews used by the common sewing panel. */
public final class TabletAccess {
    private TabletAccess() {}

    public static ItemStack preview(String id) {
        return new ItemStack(Bapp.PLUSHIES.get(id).get());
    }
}
