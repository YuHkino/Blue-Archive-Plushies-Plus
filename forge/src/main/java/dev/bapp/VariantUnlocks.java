package dev.bapp;

import static dev.bapp.VariantRules.number;
import static dev.bapp.VariantRules.parse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bapp.VariantRules.Rule;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.level.ExplosionEvent;

/** Built-in design rules. Discovery is server-owned and never consumes the catalyst. */
public final class VariantUnlocks {
    private VariantUnlocks() {}

    static VariantRules.Press pressRule(JsonObject row) {
        return VariantRules.pressRule(row);
    }

    private static final Map<String, Rule> rules = new LinkedHashMap<>();
    private static final Map<String, List<Rule>> byBase = new HashMap<>();
    private static int maxRadius;
    private static final Set<String> actions = new HashSet<>();

    static boolean listens(String action) {
        return actions.contains(action);
    }

    private static Map<String, String> bases(JsonObject buffs) {
        Map<String, String> bases = new HashMap<>();
        buffs.entrySet()
                .forEach(
                        entry -> {
                            var row = entry.getValue().getAsJsonObject();
                            if (row.has("student")) {
                                bases.put(entry.getKey(), row.get("student").getAsString());
                            }
                            if (row.has("variants")) {
                                for (var variant : row.getAsJsonArray("variants")) {
                                    bases.put(variant.getAsString(), entry.getKey());
                                }
                            }
                        });
        return bases;
    }

    static void load() {
        try (var stream =
                        Objects.requireNonNull(
                                VariantUnlocks.class.getResourceAsStream(
                                        "/bapp/variant_unlocks.json"));
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            int version = number(root, "version");
            if (root.size() != 2 || version > 3) {
                throw new IOException("Invalid version");
            }
            var rows = root.getAsJsonObject("rules");
            var signature = new StringBuilder();
            JsonObject buffs;
            try (var source =
                    new InputStreamReader(
                            Objects.requireNonNull(
                                    VariantUnlocks.class.getResourceAsStream("/bapp/buffs.json")),
                            StandardCharsets.UTF_8)) {
                buffs = JsonParser.parseReader(source).getAsJsonObject();
            }
            PartnerBuffs.recommendations(buffs);
            var bases = bases(buffs);
            for (String id : Bapp.PLUSHIES.keySet()) {
                String base = bases.getOrDefault(id, id);
                if (base.equals(id)) {
                    continue;
                }
                var rule =
                        rows.has(id)
                                ? parse(id, base, rows.getAsJsonObject(id), version)
                                : new Rule(
                                        id,
                                        base,
                                        buffs.has(id) ? "paper" : "dance",
                                        0,
                                        null,
                                        null,
                                        null);
                rules.put(id, rule);
                signature
                        .append(id)
                        .append(':')
                        .append(base)
                        .append(':')
                        .append(rule.trigger())
                        .append(':')
                        .append(rule.amount())
                        .append(':')
                        .append(
                                rule.item() == null
                                        ? ""
                                        : BuiltInRegistries.ITEM.getKey(rule.item()))
                        .append(';');
                if (rule.press() != null) {
                    signature
                            .append(rule.press().all())
                            .append(rule.press().conditions())
                            .append(';');
                }
                if (rule.event() != null) {
                    signature
                            .append(rule.event().action())
                            .append(':')
                            .append(rule.event().value())
                            .append(':')
                            .append(rule.event().all())
                            .append(rule.event().conditions())
                            .append(';');
                }
                if (!special(id) || !RoleLifecycle.active(id)) {
                    continue;
                }
                if (!RoleLifecycle.active(base)) {
                    throw new IOException("Inactive base " + base);
                }
                if (rule.event() != null) {
                    actions.add(rule.event().action());
                }
                byBase.computeIfAbsent(base, k -> new ArrayList<>()).add(rule);
                if (rule.trigger().equals("explosion")
                        || rule.event() != null && rule.amount() > 0) {
                    maxRadius = Math.max(maxRadius, rule.amount());
                }
            }
            if (!rules.keySet().containsAll(rows.keySet())) {
                throw new IOException("Unknown variant");
            }
            RoleLifecycle.bindUnlocks(signature.toString());
        } catch (IOException ex) {
            throw new IllegalStateException("Invalid variant_unlocks.json", ex);
        }
    }

    static String student(String role) {
        var rule = rules.get(role);
        return rule == null ? role : rule.base();
    }

    public static boolean special(String id) {
        var rule = rules.get(id);
        return rule != null && !rule.trigger().equals("paper");
    }

    public static Component hint(String id) {
        var rule = rules.get(id);
        if (rule.event() != null) {
            return rule.event().hint(Bapp.PLUSHIES.get(rule.base()).get().getDescription());
        }
        if (rule.press() != null) {
            return rule.press().hint(Bapp.PLUSHIES.get(rule.base()).get().getDescription());
        }
        return Component.translatable(
                Bapp.ID + ".unlock." + rule.trigger(),
                Bapp.PLUSHIES.get(rule.base()).get().getDescription(),
                rule.item() == null ? rule.amount() : rule.item().getDescription());
    }

    static void press(Player p, String base, boolean music) {
        press(p, base, music, null);
    }

    static void press(Player p, String base, boolean music, PlushEntity doll) {
        if (p.level().isClientSide || p.isSpectator() || !p.isAlive()) {
            return;
        }
        for (var rule : byBase.getOrDefault(base, List.of())) {
            boolean match =
                    switch (rule.trigger()) {
                        case "event" ->
                                rule.event().action().equals("press")
                                        && rule.event().matches(p, music, doll);
                        case "press" -> rule.press().matches(p, music);
                        case "dance" -> music;
                        case "snow" -> p.isInPowderSnow;
                        case "offhand" -> p.getOffhandItem().is(rule.item());
                        default -> false;
                    };
            if (match) {
                Patterns.discover(p, rule.design());
            }
        }
    }

    static void signal(Player p, String action, String value) {
        if (p == null || p.level().isClientSide || p.isSpectator() || !p.isAlive()) {
            return;
        }
        signalHand(p, p.getMainHandItem(), action, value);
        signalHand(p, p.getOffhandItem(), action, value);
    }

    private static void signalHand(Player p, ItemStack stack, String action, String value) {
        if (stack.getItem() instanceof PlushItem) {
            signalBase(p, Bapp.role(stack), action, value);
        }
    }

    static void signalBase(Player p, String base, String action, String value) {
        if (!listens(action) || p.level().isClientSide || p.isSpectator() || !p.isAlive()) {
            return;
        }
        for (var rule : byBase.getOrDefault(base, List.of())) {
            var event = rule.event();
            if (event != null
                    && event.action().equals(action)
                    && event.value().equals(value)
                    && event.matches(p, false)) {
                Patterns.discover(p, rule.design());
            }
        }
    }

    static void tick(Player p) {
        held(p, p.getMainHandItem(), -1);
        held(p, p.getOffhandItem(), -1);
        if (listens("wear")) {
            signalHand(p, p.getItemBySlot(EquipmentSlot.HEAD), "wear", "");
        }
    }

    static void explosion(ExplosionEvent.Detonate event) {
        if (maxRadius == 0 || event.getLevel().isClientSide) {
            return;
        }
        var center = event.getExplosion().center();
        for (var p : event.getLevel().players()) {
            double distance = p.distanceToSqr(center);
            if (distance > maxRadius * maxRadius) {
                continue;
            }
            held(p, p.getMainHandItem(), distance);
            held(p, p.getOffhandItem(), distance);
        }
    }

    static void held(Player p, ItemStack stack, double distanceSquared) {
        if (!(stack.getItem() instanceof PlushItem)
                || p.level().isClientSide
                || p.isSpectator()
                || !p.isAlive()) {
            return;
        }
        for (var rule : byBase.getOrDefault(Bapp.role(stack), List.of())) {
            if (distanceSquared >= 0) {
                if (distanceSquared <= rule.amount() * rule.amount()
                        && (rule.trigger().equals("explosion")
                                || rule.event() != null
                                        && rule.amount() > 0
                                        && rule.event().matches(p, false))) {
                    Patterns.discover(p, rule.design());
                }
            } else if (rule.event() != null) {
                if (rule.event().sampled(p, stack)) {
                    Patterns.discover(p, rule.design());
                }
            } else if (rule.trigger().equals("minecart")
                    && p.getVehicle() instanceof AbstractMinecart) {
                Patterns.discover(p, rule.design());
            } else if (rule.trigger().equals("biomes")
                    && !Patterns.known(p, rule.design())
                    && p.level().hasChunkAt(p.blockPosition())) {
                p.level()
                        .getBiome(p.blockPosition())
                        .unwrapKey()
                        .ifPresent(key -> visit(p, rule.design(), key.location()));
            }
        }
    }

    static void visit(Player p, String design, ResourceLocation biome) {
        var rule = rules.get(design);
        if (rule == null
                || !rule.trigger().equals("biomes")
                || p.isSpectator()
                || p.level().isClientSide
                || Patterns.known(p, design)) {
            return;
        }
        var data = Patterns.data(p);
        String key = "biomes/" + design;
        if (!data.contains(key)) {
            data.put(key, new CompoundTag());
        }
        var visited = data.getCompound(key);
        if (!visited.contains(biome.toString())) {
            visited.putBoolean(biome.toString(), true);
        }
        if (visited.size() >= rule.amount()) {
            Patterns.discover(p, design);
            data.remove(key);
        }
    }
}
