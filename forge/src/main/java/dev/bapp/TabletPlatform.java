package dev.bapp;

import net.minecraft.network.chat.Component;

/** Catalogue queries used by the common sewing panel. */
public final class TabletPlatform {
    private TabletPlatform() {}

    public static boolean special(String id) {
        return VariantUnlocks.special(id);
    }

    public static Component hint(String id) {
        return VariantUnlocks.hint(id);
    }
}
