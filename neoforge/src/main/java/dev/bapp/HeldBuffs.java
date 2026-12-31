package dev.bapp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies the vanilla effects granted by dolls held in either hand. Vanilla dims and brightens
 * Night Vision once at most 200 ticks remain, so the shared duration must stay safely above that
 * window; otherwise holding the doll blinks the screen.
 */
public final class HeldBuffs {
    public static final int DURATION = 300;
    private static Map<String, Buff> byDoll = Map.of();

    private static final String KEY = Bapp.ID + ":ability";
    private static final EffectCure GRANTED = EffectCure.get(Bapp.ID + ":held");

    /** Maximum vanilla amplifier reached at bond level 5. Values are zero-based. */
    private static final Map<String, Integer> BOND_CAPS =
            Map.ofEntries(
                    Map.entry("minecraft:resistance", 1),
                    Map.entry("minecraft:strength", 1),
                    Map.entry("minecraft:absorption", 1),
                    Map.entry("minecraft:regeneration", 1),
                    Map.entry("minecraft:health_boost", 1),
                    Map.entry("minecraft:speed", 2),
                    Map.entry("minecraft:haste", 2),
                    Map.entry("minecraft:luck", 2),
                    Map.entry("minecraft:jump_boost", 2),
                    Map.entry("minecraft:invisibility", 0),
                    Map.entry("minecraft:fire_resistance", 0),
                    Map.entry("minecraft:night_vision", 0),
                    Map.entry("minecraft:water_breathing", 0),
                    Map.entry("minecraft:slow_falling", 0));

    private static final Map<String, String> VARIANTS = new LinkedHashMap<>();
    private static final Map<String, Buff> ALLOWED = new LinkedHashMap<>();

    public static Map<String, String> variants() {
        return Collections.unmodifiableMap(VARIANTS);
    }

    // Some outfits already had their own paper recipe before student files existed.
    private static final Map<String, String> STUDENTS = new LinkedHashMap<>();

    public static String student(String id) {
        return STUDENTS.getOrDefault(id, VARIANTS.getOrDefault(id, id));
    }

    public static List<Buff> choices() {
        return List.copyOf(ALLOWED.values());
    }

    public record Buff(Holder<MobEffect> effect, int amplifier) {
        public Component label() {
            Component name = effect.value().getDisplayName();
            return amplifier == 0
                    ? name
                    : Component.empty().append(name).append(" " + roman(amplifier + 1));
        }

        private MobEffectInstance instance(int actualAmplifier) {
            var instance = new MobEffectInstance(effect, DURATION, actualAmplifier);
            instance.getCures().add(GRANTED);
            return instance;
        }
    }

    private HeldBuffs() {}

    static void load() {
        Map<String, Buff> loaded = new LinkedHashMap<>();
        try (var stream = HeldBuffs.class.getResourceAsStream("/bapp/effects.json")) {
            if (stream != null) {
                var effects =
                        JsonParser.parseReader(
                                        new InputStreamReader(stream, StandardCharsets.UTF_8))
                                .getAsJsonArray();
                for (var element : effects) {
                    var key = ResourceLocation.parse(element.getAsString());
                    var effect = BuiltInRegistries.MOB_EFFECT.getHolder(key).orElseThrow();
                    if (!key.getNamespace().equals("minecraft")
                            || !effect.value().isBeneficial()
                            || ALLOWED.putIfAbsent(key.toString(), new Buff(effect, 0)) != null) {
                        throw new IllegalStateException("Invalid or duplicate effect " + key);
                    }
                }
                if (ALLOWED.isEmpty()) {
                    throw new IllegalStateException("Empty effect catalogue");
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        boolean legacy = ALLOWED.isEmpty();
        try (var stream =
                        Objects.requireNonNull(
                                HeldBuffs.class.getResourceAsStream("/bapp/buffs.json"),
                                "Missing buff catalogue");
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : root.entrySet()) {
                String base = entry.getKey();
                if (!Bapp.PLUSHIES.containsKey(base)) {
                    throw new IllegalStateException("Buff entry for unknown plush: " + base);
                }
                JsonObject row = entry.getValue().getAsJsonObject();
                if (row.has("student")) {
                    var parent = row.get("student").getAsString();
                    if (!root.has(parent)
                            || parent.equals(base)
                            || root.getAsJsonObject(parent).has("student")
                            || row.has("variants")) {
                        throw new IllegalStateException("Invalid student link " + base);
                    }
                    STUDENTS.put(base, parent);
                }
                JsonElement rawEffect = row.get("effect");
                if (rawEffect == null || !rawEffect.isJsonPrimitive()) {
                    throw new IllegalStateException("Buff entry " + base + " needs an effect id");
                }
                ResourceLocation id = ResourceLocation.tryParse(rawEffect.getAsString());
                if (id == null) {
                    throw new IllegalStateException(
                            "Invalid effect id for " + base + ": " + rawEffect);
                }
                Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
                if (effect == null) {
                    throw new IllegalStateException("Unknown mob effect for " + base + ": " + id);
                }
                int amplifier = row.has("amplifier") ? row.get("amplifier").getAsInt() : 0;
                if (amplifier != 0
                        || !id.getNamespace().equals("minecraft")
                        || !effect.value().isBeneficial()) {
                    throw new IllegalStateException(
                            "Buff amplifier for "
                                    + base
                                    + " must be zero for an allowed vanilla benefit");
                }
                Buff buff = new Buff(effect, amplifier);
                if (legacy) {
                    ALLOWED.putIfAbsent(id.toString(), buff);
                } else if (!ALLOWED.containsKey(id.toString())) {
                    throw new IllegalStateException("Unlisted recommendation " + id);
                }
                if (ALLOWED.size() > 14) {
                    throw new IllegalStateException("Sewing UI supports 14 effects");
                }
                if (loaded.put(base, buff) != null) {
                    throw new IllegalStateException("Duplicate buff entry for plush: " + base);
                }
                if (!row.has("variants")) {
                    continue;
                }
                if (!row.get("variants").isJsonArray()) {
                    throw new IllegalStateException(
                            "Buff variants for " + base + " must be an array");
                }
                for (JsonElement variantElement : row.getAsJsonArray("variants")) {
                    String variant = variantElement.getAsString();
                    VARIANTS.put(variant, base);
                    if (!Bapp.PLUSHIES.containsKey(variant)) {
                        throw new IllegalStateException(
                                "Buff entry " + base + " names an unknown variant: " + variant);
                    }
                    if (loaded.put(variant, buff) != null) {
                        throw new IllegalStateException(
                                "Plush has more than one buff entry: " + variant);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unreadable held buff catalogue", e);
        }
        for (String id : Bapp.PLUSHIES.keySet()) {
            if (!RoleLifecycle.legacy(id) && !loaded.containsKey(id)) {
                throw new IllegalStateException("Missing held buff for plush: " + id);
            }
        }
        byDoll = Collections.unmodifiableMap(loaded);
    }

    public static Buff forDoll(String id) {
        return byDoll.get(id);
    }

    public static Buff recommended(ItemStack stack) {
        return byDoll.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    public static void initialize(ItemStack stack) {
        if (!stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(KEY)) {
            CustomData.update(
                    DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, "locked"));
        }
    }

    private static String choice(ItemStack stack) {
        if (!(stack.getItem() instanceof PlushItem)) {
            return "locked";
        }
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .getUnsafe()
                .getString(KEY);
    }

    // Unknown or malformed upgrades must not be discarded during unlinking.
    static boolean locked(ItemStack stack) {
        return "locked".equals(choice(stack));
    }

    public static boolean unlocked(ItemStack stack) {
        String key = choice(stack);
        return key.equals("off") || ALLOWED.containsKey(key);
    }

    public static Buff forStack(ItemStack stack) {
        return stack.getItem() instanceof PlushItem && !RoleLifecycle.legacy(Companions.role(stack))
                ? ALLOWED.get(choice(stack))
                : null;
    }

    /** Returns the effective zero-based vanilla amplifier for a player's bond level. */
    public static int amplifier(Buff buff, int bondLevel) {
        if (buff == null) {
            return -1;
        }
        String id = buff.effect().unwrapKey().orElseThrow().location().toString();
        int cap = BOND_CAPS.getOrDefault(id, buff.amplifier());
        int growth = Math.max(0, (bondLevel - 1) / 2);
        return Math.max(buff.amplifier(), Math.min(cap, buff.amplifier() + growth));
    }

    public static void select(ItemStack stack, Buff buff) {
        if (!(stack.getItem() instanceof PlushItem)
                || (buff != null && !ALLOWED.containsValue(buff))) {
            throw new IllegalArgumentException("Invalid plush upgrade");
        }
        String key =
                buff == null
                        ? "off"
                        : buff.effect().unwrapKey().orElseThrow().location().toString();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, key));
    }

    public static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide) {
            apply(player);
        }
    }

    // Vanilla updates an existing instance in place. Relinquish ownership when another
    // source takes over, so a later hand change cannot dispel that source.
    public static void external(MobEffectEvent.Added event) {
        var old = event.getOldEffectInstance();
        var incoming = event.getEffectInstance();
        if (old != null
                && !incoming.getCures().contains(GRANTED)
                && incoming.getAmplifier() >= old.getAmplifier()) {
            old.getCures().remove(GRANTED);
        }
    }

    public static void apply(Player player) {
        ItemStack source = ItemStack.EMPTY;
        Buff selected = null;
        for (ItemStack candidate :
                List.of(
                        player.getMainHandItem(),
                        player.getOffhandItem(),
                        player.getItemBySlot(EquipmentSlot.HEAD))) {
            Buff candidateBuff = forStack(candidate);
            if (candidateBuff != null && ServiceDesk.permitted(player, candidate)) {
                source = candidate;
                selected = candidateBuff;
                break;
            }
        }
        for (var active : List.copyOf(player.getActiveEffects())) {
            if (active.getCures().contains(GRANTED)
                    && (selected == null || !selected.effect().equals(active.getEffect()))) {
                player.removeEffect(active.getEffect());
            }
        }
        if (selected == null) {
            return;
        }
        int actualAmplifier = amplifier(selected, Companions.level(player, source));
        var active = player.getEffect(selected.effect());
        if (active != null && !active.getCures().contains(GRANTED)) {
            return;
        }
        if (active != null && active.isInfiniteDuration()) {
            return;
        }
        if (active != null
                && active.getAmplifier() == actualAmplifier
                && active.getDuration() > 250) {
            return;
        }
        if (active != null
                && active.getCures().contains(GRANTED)
                && active.getAmplifier() != actualAmplifier) {
            player.removeEffect(selected.effect());
        }
        player.addEffect(selected.instance(actualAmplifier));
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
