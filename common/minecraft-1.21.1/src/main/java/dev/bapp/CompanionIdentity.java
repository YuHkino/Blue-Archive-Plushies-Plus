package dev.bapp;

import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Shared item fields and registry rows. Only a world ledger can authorize an existing serial. */
final class CompanionIdentity {
    private CompanionIdentity() {}

    static final String FABRIC_FILE = Bapp.ID + "_fabric_companions";

    static final String PREFIX = Bapp.ID + ":",
            SERIAL = PREFIX + "serial",
            HOLDER = PREFIX + "holder";

    static UUID read(ItemStack stack, String key) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    static boolean numbered(CompoundTag tag, int count) {
        return count == 1
                && tag.hasUUID(SERIAL)
                && tag.hasUUID(HOLDER)
                && (!tag.contains(PREFIX + "erased_for") || tag.hasUUID(PREFIX + "erased_for"));
    }

    static void protect(ItemStack stack) {
        if (stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .contains(PREFIX + "plain")) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(PREFIX + "plain"));
        }
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
    }

    static CompoundTag entry(UUID owner, String role) {
        var row = new CompoundTag();
        row.putUUID("owner", owner);
        row.putString("role", role);
        return row;
    }

    static boolean matches(CompoundTag row, UUID owner, String role) {
        return row.hasUUID("owner")
                && row.getUUID("owner").equals(owner)
                && row.getString("role").equals(role);
    }

    static String shortId(UUID id) {
        if (id == null) {
            return "--------";
        }
        long value =
                id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 19);
        String alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
        char[] out = new char[7];
        for (int i = 0; i < out.length; i++) {
            out[i] = alphabet.charAt((int) (value & 31));
            value >>>= 5;
        }
        return new String(out);
    }
}
