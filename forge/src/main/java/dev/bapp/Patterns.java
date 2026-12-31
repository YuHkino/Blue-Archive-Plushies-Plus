package dev.bapp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Permanent unlocks live in Forge's death-persistent player tag, not in a particular station. */
public final class Patterns {
    private static final String KEY = Bapp.ID + ":patterns";

    static CompoundTag data(Player player) {
        var root = player.getPersistentData();
        if (!root.contains(ServerPlayer.PERSISTED_NBT_TAG)) {
            root.put(ServerPlayer.PERSISTED_NBT_TAG, new CompoundTag());
        }
        var kept = root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!kept.contains(KEY)) {
            kept.put(KEY, new CompoundTag());
        }
        return kept.getCompound(KEY);
    }

    public static boolean known(Player player, String id) {
        return data(player).getBoolean("doll/" + id);
    }

    public static boolean collected(Player player, String id) {
        return data(player).getBoolean("collected/" + id);
    }

    static void collect(Player player, String id) {
        if (player.level().isClientSide || player.isSpectator()) {
            return;
        }
        var tag = data(player);
        String key = "collected/" + id;
        if (!tag.getBoolean(key)) {
            tag.putBoolean(key, true);
        }
    }

    static void learn(Player player, String id) {
        var data = data(player);
        data.putBoolean("doll/" + id, true);
    }

    static void discover(Player player, String variant) {
        if (player.level().isClientSide
                || player.isSpectator()
                || !RoleLifecycle.active(variant)
                || !VariantUnlocks.special(variant)
                || known(player, variant)) {
            return;
        }
        learn(player, variant);
        player.displayClientMessage(
                Component.translatable(
                        Bapp.ID + ".sew.found", Bapp.PLUSHIES.get(variant).get().getDescription()),
                false);
    }
}
