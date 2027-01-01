package dev.bapp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

final class PartnerBuffs {
    private static final String KEY = CompanionIdentity.PREFIX + "ability";
    static final Map<String, Holder<MobEffect>> choices = new LinkedHashMap<>();
    static final SewingCosts.Cost COST =
            new SewingCosts.Cost(
                    new SewingCosts.Need(List.of(Items.AMETHYST_SHARD), 1),
                    new SewingCosts.Need(List.of(Items.STRING), 2));

    private record Grant(MobEffectInstance instance, int amplifier, long expires) {}

    private static final Map<Player, Grant> grants = new WeakHashMap<>();

    static void init() {
        try (var in = PartnerBuffs.class.getResourceAsStream("/bapp/effects.json");
                var reader =
                        new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8)) {
            for (var value : JsonParser.parseReader(reader).getAsJsonArray()) {
                var id = ResourceLocation.parse(value.getAsString());
                var effect = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElseThrow();
                if (!id.getNamespace().equals("minecraft")
                        || effect.value().isInstantenous()
                        || choices.putIfAbsent(id.getPath(), effect) != null) {
                    throw new IllegalArgumentException(id.toString());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final Map<String, String> recommended = new HashMap<>();

    static void recommendations(JsonObject buffs) {
        buffs.entrySet()
                .forEach(
                        entry -> {
                            var row = entry.getValue().getAsJsonObject();
                            var id = ResourceLocation.parse(row.get("effect").getAsString());
                            if (!id.getNamespace().equals("minecraft")
                                    || !choices.containsKey(id.getPath())) {
                                throw new IllegalArgumentException(
                                        "Invalid recommended effect for " + entry.getKey());
                            }
                            recommended.put(entry.getKey(), id.getPath());
                            if (row.has("variants")) {
                                for (var variant : row.getAsJsonArray("variants")) {
                                    recommended.put(variant.getAsString(), id.getPath());
                                }
                            }
                        });
    }

    static String recommendation(ItemStack stack) {
        return recommended.get(Partners.role(stack));
    }

    static int preferred(ItemStack stack) {
        var key = choice(stack);
        if (!choices.containsKey(key)) {
            key = recommendation(stack);
        }
        return Math.max(0, List.copyOf(choices.keySet()).indexOf(key));
    }

    static String choice(ItemStack stack) {
        var id =
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .getUnsafe()
                        .getString(KEY);
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    static boolean install(Player p, ItemStack stack, String key) {
        if (!PartnerLife.owned(p, stack)
                || !Partners.canPlace((ServerLevel) p.level(), p, stack)
                || !p.isAlive()
                || (!key.equals("off") && !choices.containsKey(key))) {
            return false;
        }
        String old = choice(stack);
        if (old.equals(key)) {
            return false;
        }
        if (old.equals("locked")) {
            if (key.equals("off") || !p.isCreative() && !COST.pay(p.getInventory().items, true)) {
                return false;
            }
        } else if (!old.equals("off") && !choices.containsKey(old)) {
            return false;
        }
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                t -> t.putString(KEY, key.equals("off") ? key : "minecraft:" + key));
        p.getInventory().setChanged();
        if (!key.equals("off")) {
            PartnerLife.event(p, stack, "buff");
        }
        return true;
    }

    static int amplifier(String key, int level) {
        int cap =
                switch (key) {
                    case "resistance", "strength", "absorption", "regeneration", "health_boost" ->
                            1;
                    case "speed", "haste", "luck", "jump_boost" -> 2;
                    default -> 0;
                };
        return Math.clamp((level - 1) / 2, 0, cap);
    }

    static void apply(Player p) {
        Holder<MobEffect> selected = null;
        int amp = 0;
        if (p.isAlive() && !p.isSpectator()) {
            for (int slot = 0; slot < 3; slot++) {
                var stack =
                        switch (slot) {
                            case 0 -> p.getMainHandItem();
                            case 1 -> p.getOffhandItem();
                            default -> p.getItemBySlot(EquipmentSlot.HEAD);
                        };
                if (!(stack.getItem() instanceof PlushItem)) {
                    continue;
                }
                var key = choice(stack);
                var effect = choices.get(key);
                if (effect == null
                        || !PartnerLife.owned(p, stack)
                        || PartnerLedger.get((ServerLevel) p.level()).placed(Partners.id(stack))
                        || Partners.duplicate(p, Partners.id(stack), stack)) {
                    continue;
                }
                selected = effect;
                amp = amplifier(key, PartnerLife.level(p, stack));
                break;
            }
        }
        long now = p.level().getGameTime();
        var grant = grants.get(p);
        if (grant != null) {
            var instance = grant.instance();
            var old = instance.getEffect();
            // Relinquish if vanilla merged another source into the same instance.
            boolean ours =
                    p.getEffect(old) == instance
                            && instance.getAmplifier() == grant.amplifier()
                            && !instance.isInfiniteDuration()
                            && instance.getDuration() <= grant.expires() - now + 1;
            if (ours
                    && old.equals(selected)
                    && amp == grant.amplifier()
                    && instance.getDuration() > 250) {
                return;
            }
            if (ours && (!old.equals(selected) || amp != grant.amplifier())) {
                p.removeEffect(old);
            }
            grants.remove(p);
            if (ours && old.equals(selected) && amp == grant.amplifier()) {
                p.addEffect(new MobEffectInstance(old, 300, amp, false, false, true));
                if (p.getEffect(old) == instance) {
                    grants.put(p, new Grant(instance, amp, now + 300));
                }
                return;
            }
        }
        if (selected == null || p.getEffect(selected) != null) {
            return;
        }
        var next = new MobEffectInstance(selected, 300, amp, false, false, true);
        if (p.addEffect(next)) {
            grants.put(p, new Grant(next, amp, now + 300));
        }
    }
}
