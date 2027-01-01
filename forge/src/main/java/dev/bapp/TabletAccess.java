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
        return Bapp.STATION.get();
    }

    public static ItemLike pattern() {
        return Bapp.PATTERN.get();
    }

    public static ItemLike tablet() {
        return Bapp.TABLET.get();
    }

    public static ItemStack preview(String id) {
        return new ItemStack(Bapp.PLUSHIES.get(id).get());
    }

    public static String base(String id) {
        return VariantUnlocks.student(id);
    }

    public static boolean plush(ItemStack stack) {
        return stack.getItem() instanceof PlushItem;
    }

    public static boolean standard(ItemStack stack) {
        return Partners.standard(stack);
    }

    public static UUID id(ItemStack stack) {
        return stack.getItem() instanceof PlushItem ? Partners.id(stack) : null;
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
