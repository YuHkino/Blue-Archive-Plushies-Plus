package dev.bapp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies the vanilla effects granted by dolls held in either hand.
 * Vanilla dims and brightens Night Vision once at most 200 ticks remain, so the shared
 * duration must stay safely above that window; otherwise holding the doll blinks the screen.
 */
public final class HeldBuffs {
    public static final int DURATION = 300;
    private static Map<String, Buff> byDoll = Map.of();

    public record Buff(Holder<MobEffect> effect, int amplifier) {
        public Component label() {
            Component name = effect.value().getDisplayName();
            return amplifier == 0 ? name : Component.empty().append(name).append(" " + roman(amplifier + 1));
        }

        private MobEffectInstance instance() {
            return new MobEffectInstance(effect, DURATION, amplifier);
        }
    }

    private HeldBuffs() {}

    static void load() {
        Map<String, Buff> loaded = new LinkedHashMap<>();
        try (var stream = Objects.requireNonNull(HeldBuffs.class.getResourceAsStream("/bapp/buffs.json"), "Missing buff catalogue");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : root.entrySet()) {
                String base = entry.getKey();
                if (!Bapp.PLUSHIES.containsKey(base)) throw new IllegalStateException("Buff entry for unknown plush: " + base);
                JsonObject row = entry.getValue().getAsJsonObject();
                JsonElement rawEffect = row.get("effect");
                if (rawEffect == null || !rawEffect.isJsonPrimitive()) {
                    throw new IllegalStateException("Buff entry " + base + " needs an effect id");
                }
                ResourceLocation id = ResourceLocation.tryParse(rawEffect.getAsString());
                if (id == null) throw new IllegalStateException("Invalid effect id for " + base + ": " + rawEffect);
                Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
                if (effect == null) throw new IllegalStateException("Unknown mob effect for " + base + ": " + id);
                int amplifier = row.has("amplifier") ? row.get("amplifier").getAsInt() : 0;
                if (amplifier < 0 || amplifier > 255) {
                    throw new IllegalStateException("Buff amplifier for " + base + " must be between 0 and 255");
                }
                Buff buff = new Buff(effect, amplifier);
                if (loaded.put(base, buff) != null) throw new IllegalStateException("Duplicate buff entry for plush: " + base);
                if (!row.has("variants")) continue;
                if (!row.get("variants").isJsonArray()) {
                    throw new IllegalStateException("Buff variants for " + base + " must be an array");
                }
                for (JsonElement variantElement : row.getAsJsonArray("variants")) {
                    String variant = variantElement.getAsString();
                    if (!Bapp.PLUSHIES.containsKey(variant)) {
                        throw new IllegalStateException("Buff entry " + base + " names an unknown variant: " + variant);
                    }
                    if (loaded.put(variant, buff) != null) {
                        throw new IllegalStateException("Plush has more than one buff entry: " + variant);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unreadable held buff catalogue", e);
        }
        for (String id : Bapp.PLUSHIES.keySet()) {
            if (!loaded.containsKey(id)) throw new IllegalStateException("Missing held buff for plush: " + id);
        }
        byDoll = Collections.unmodifiableMap(loaded);
    }

    public static Buff forDoll(String id) {
        return byDoll.get(id);
    }

    public static Buff forStack(ItemStack stack) {
        if (!(stack.getItem() instanceof PlushItem)) return null;
        return byDoll.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    public static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        apply(player);
    }

    /** Merges both hands by amplifier, then raises weaker effects without shortening stronger potions. */
    public static void apply(Player player) {
        Map<Holder<MobEffect>, Buff> strongest = new LinkedHashMap<>();
        for (InteractionHand hand : InteractionHand.values()) {
            Buff buff = forStack(player.getItemInHand(hand));
            if (buff == null) continue;
            Buff previous = strongest.get(buff.effect());
            if (previous == null || buff.amplifier() > previous.amplifier()) strongest.put(buff.effect(), buff);
        }
        for (Buff buff : strongest.values()) {
            MobEffectInstance active = player.getEffect(buff.effect());
            if (active != null && active.getAmplifier() > buff.amplifier()) continue;
            if (active != null && active.getAmplifier() == buff.amplifier() && active.getDuration() >= DURATION) continue;
            player.addEffect(buff.instance());
        }
    }

    private static String roman(int value) {
        int[] numbers = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < numbers.length; i++) {
            while (value >= numbers[i]) {
                out.append(symbols[i]);
                value -= numbers[i];
            }
        }
        return out.toString();
    }
}
