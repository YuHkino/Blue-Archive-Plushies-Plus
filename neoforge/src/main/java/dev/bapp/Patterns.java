package dev.bapp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;

/** Permanent unlocks live in NeoForge's death-persistent player tag, not in a particular station. */
public final class Patterns {
    private static final String KEY = Bapp.ID + ":patterns";
    private static CompoundTag data(Player player) {
        var root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        var kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!kept.contains(KEY)) kept.put(KEY,new CompoundTag());
        return kept.getCompound(KEY);
    }
    public static boolean first(Player player) { return !data(player).getBoolean("claimed"); }
    public static boolean known(Player player, String id) { return data(player).getBoolean("doll/"+id); }

    public static boolean collected(Player player,String id) { return data(player).getBoolean("collected/"+id); }

    static void collect(Player player,String id) {
        if (player.level().isClientSide || player.isSpectator()) return;
        var tag=data(player);
        String key="collected/"+id;
        if (!tag.getBoolean(key)) tag.putBoolean(key,true);
    }

    static void learn(Player player, String id) {
        var data = data(player);
        data.putBoolean("doll/"+id,true);
        data.putBoolean("claimed",true);
    }

    static void discover(Player player, Item doll) {
        if (player.level().isClientSide) return;
        String base = BuiltInRegistries.ITEM.getKey(doll).getPath();
        for (var entry : HeldBuffs.variants().entrySet()) {
            String variant = entry.getKey();
            if (!entry.getValue().equals(base) || known(player,variant)) continue;
            data(player).putBoolean("doll/"+variant,true);
            player.displayClientMessage(Component.translatable(Bapp.ID+".sew.found",
                    Bapp.PLUSHIES.get(variant).get().getDescription()),false);
        }
    }
}
