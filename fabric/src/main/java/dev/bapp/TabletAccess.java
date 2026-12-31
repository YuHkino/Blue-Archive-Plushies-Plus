package dev.bapp;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Registry and gameplay lookups for the shared tablet. No client classes here. */
public final class TabletAccess {
    private TabletAccess() {}

    public static ItemLike station() {
        return Bapp.STATION;
    }

    public static ItemLike pattern() {
        return Bapp.PATTERN;
    }

    public static ItemLike tablet() {
        return Bapp.TABLET;
    }

    public static ItemStack preview(String id) {
        return new ItemStack(Bapp.PLUSHIES.get(id));
    }

    public static String base(String id) {
        return Patterns.student(id);
    }

    public static boolean plush(ItemStack stack) {
        return stack.getItem() instanceof PlushItem;
    }

    public static boolean standard(ItemStack stack) {
        return FabricPartners.standard(stack);
    }

    public static UUID id(ItemStack stack) {
        return stack.getItem() instanceof PlushItem ? FabricPartners.id(stack) : null;
    }

    public static Set<String> roles() {
        return Collections.unmodifiableSet(Bapp.PLUSHIES.keySet());
    }

    public static Iterable<String> searchRoles() {
        return RoleLifecycle.designs();
    }

    public static int limit() {
        return Bapp.MAX_DESIGNS;
    }
}
