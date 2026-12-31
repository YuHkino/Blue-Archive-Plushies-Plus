package dev.bapp;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class PartnerSettings {
    private static final Properties config = new Properties();

    static void load() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("bapp.properties");
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                config.load(reader);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read bapp.properties", e);
            }
        }
    }

    static boolean enabled(String key, boolean fallback) {
        return Boolean.parseBoolean(
                System.getProperty(
                        "bapp." + key, config.getProperty(key, Boolean.toString(fallback))));
    }

    static boolean registration() {
        return enabled("allowCompanionRegistration", true);
    }

    public static boolean allowed(Player player, ItemStack stack) {
        return player.level().isClientSide
                || !(stack.getItem() instanceof PlushItem)
                || !enabled("bindOwner", false)
                || FabricPartners.standard(stack)
                || PartnerLife.owned(player, stack);
    }
}
