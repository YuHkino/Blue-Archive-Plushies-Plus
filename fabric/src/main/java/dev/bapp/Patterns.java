package dev.bapp;

import com.google.gson.JsonObject;
import dev.bapp.VariantRules.Rule;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class Patterns {
    private static final AttachmentType<CompoundTag> DATA =
            AttachmentRegistry.<CompoundTag>builder()
                    .persistent(CompoundTag.CODEC)
                    .copyOnDeath()
                    .buildAndRegister(Bapp.id("patterns"));
    private static final Map<String, Rule> rules = new LinkedHashMap<>();
    private static final Set<String> EVENTS =
            Set.of(
                    "hold",
                    "press",
                    "ride",
                    "swim",
                    "dive",
                    "glide",
                    "sprint",
                    "crouch",
                    "climb",
                    "burning",
                    "freezing",
                    "levitating",
                    "explosion",
                    "place",
                    "retrieve",
                    "wear",
                    "squeeze",
                    "mine",
                    "travel",
                    "kill",
                    "bond",
                    "rescue",
                    "trade",
                    "fish",
                    "craft",
                    "smelt",
                    "eat",
                    "drink",
                    "tame",
                    "breed",
                    "pin");

    static Rule parse(String role, String base, JsonObject row, int version) {
        try {
            var rule = VariantRules.parse(role, base, row, version);
            var event = rule.event();
            if (event != null && !EVENTS.contains(event.action())) {
                throw new IllegalArgumentException(
                        "Unsupported Fabric event "
                                + event.action()
                                + " "
                                + event.conditions().keySet());
            }
            return rule;
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException(
                    "variant_unlocks.json: " + role + " " + row, invalid);
        }
    }

    static void init(JsonObject buffs) {
        PartnerBuffs.recommendations(buffs);
        var bases = new LinkedHashMap<String, String>();
        var root = Bapp.rules;
        int version = VariantRules.number(root, "version");
        if (root.size() != 2 || version > 3) {
            throw new IllegalArgumentException("Invalid variant_unlocks.json version");
        }
        var rows = root.getAsJsonObject("rules");
        buffs.entrySet()
                .forEach(
                        entry -> {
                            var details = entry.getValue().getAsJsonObject();
                            if (details.has("student")) {
                                bases.put(entry.getKey(), details.get("student").getAsString());
                            }
                            if (details.has("variants")) {
                                for (var variant : details.getAsJsonArray("variants")) {
                                    bases.put(variant.getAsString(), entry.getKey());
                                }
                            }
                        });
        if (!bases.keySet().containsAll(rows.keySet())) {
            throw new IllegalArgumentException("Unknown variant " + rows.keySet());
        }
        bases.forEach(
                (role, base) -> {
                    if (!Bapp.PLUSHIES.containsKey(base) || !Bapp.PLUSHIES.containsKey(role)) {
                        throw new IllegalArgumentException(
                                "Unknown role " + role + " or base " + base);
                    }
                    if (!RoleLifecycle.active(role)) {
                        return;
                    }
                    var row = rows.getAsJsonObject(role);
                    if (row == null) {
                        row = new JsonObject();
                        row.addProperty("trigger", buffs.has(role) ? "paper" : "dance");
                    }
                    var rule = parse(role, base, row, version);
                    if (!rule.trigger().equals("paper") && !RoleLifecycle.active(base)) {
                        throw new IllegalArgumentException("Inactive base " + base);
                    }
                    rules.put(role, rule);
                });
        RoleLifecycle.bindUnlocks(bases + ";" + root);
        if (listens("travel")) {
            ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register(
                    (player, from, to) -> signalHands(player, "travel", ""));
        }
        if (listens("mine")) {
            PlayerBlockBreakEvents.AFTER.register(
                    (world, player, pos, state, entity) ->
                            signalHands(
                                    player,
                                    "mine",
                                    BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()));
        }
        if (listens("kill")) {
            ServerLivingEntityEvents.AFTER_DEATH.register(
                    (victim, source) -> {
                        if (source.getEntity() instanceof Player player && player != victim) {
                            signalHands(
                                    player,
                                    "kill",
                                    BuiltInRegistries.ENTITY_TYPE
                                            .getKey(victim.getType())
                                            .toString());
                        }
                    });
        }
        ServerTickEvents.END_WORLD_TICK.register(
                world -> {
                    Music.tick(world);
                    if (world.getGameTime() % 20 == 0) {
                        world.players().forEach(Patterns::inventory);
                    }
                    if (world.getGameTime() % 10 == 0) {
                        world.players().forEach(Patterns::held);
                    }
                });
    }

    private static boolean listens(String action) {
        return rules.values().stream()
                .anyMatch(rule -> rule.event() != null && rule.event().action().equals(action));
    }

    public static void signalHands(Player p, String action, String value) {
        if (p == null || p.level().isClientSide) {
            return;
        }
        if (action.equals("trade")) {
            PartnerLife.milestone(p, "trade");
        }
        if (action.equals("tame") && value.equals("minecraft:wolf")) {
            PartnerLife.milestone(p, "wolf");
        }
        if (!listens(action)) {
            return;
        }
        signal(p, p.getMainHandItem().getItem(), action, value);
        signal(p, p.getOffhandItem().getItem(), action, value);
    }

    static void signal(Player p, Item base, String action, String value) {
        if (!(base instanceof PlushItem)
                || p.level().isClientSide
                || p.isSpectator()
                || !p.isAlive()) {
            return;
        }
        for (var rule : rules.values()) {
            var event = rule.event();
            if (event != null
                    && Bapp.PLUSHIES.get(rule.base()) == base
                    && event.action().equals(action)
                    && event.value().equals(value)
                    && event.matches(p, false)) {
                discover(p, rule);
            }
        }
    }

    public static String student(String role) {
        var rule = rules.get(role);
        return rule == null ? role : rule.base();
    }

    static boolean collected(Player p, String role) {
        var tag = p.getAttached(DATA);
        return tag != null && tag.getBoolean("collected/" + role);
    }

    static void collect(Player p, ItemStack stack) {
        if (!(stack.getItem() instanceof PlushItem) || p.isSpectator()) {
            return;
        }
        String role = FabricPartners.role(stack);
        if (!RoleLifecycle.active(role) || collected(p, role)) {
            return;
        }
        var tag = copy(p);
        tag.putBoolean("collected/" + role, true);
        long count =
                RoleLifecycle.designs().stream()
                        .filter(id -> tag.getBoolean("collected/" + id))
                        .count();
        for (int limit : new int[] {5, 15, 34}) {
            if (count >= limit) {
                PartnerLife.award(p, "set" + limit);
            }
        }
        p.setAttached(DATA, tag);
    }

    static void inventory(Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            collect(p, inv.getItem(i));
        }
    }

    static Component hint(String role) {
        var rule = rules.get(role);
        var base = Bapp.PLUSHIES.get(rule.base()).getDescription();
        if (rule.event() != null) {
            return rule.event().hint(base);
        }
        if (rule.press() != null) {
            return rule.press().hint(base);
        }
        return Component.translatable(
                Bapp.ID + ".unlock." + rule.trigger(),
                base,
                rule.item() == null ? rule.amount() : rule.item().getDescription());
    }

    static boolean special(String role) {
        var rule = rules.get(role);
        return rule != null && !rule.trigger().equals("paper");
    }

    static boolean known(Player p, String role) {
        var tag = p.getAttached(DATA);
        return tag != null && tag.getBoolean("doll/" + role);
    }

    private static CompoundTag copy(Player p) {
        var old = p.getAttached(DATA);
        return old == null ? new CompoundTag() : old.copy();
    }

    static void learn(Player p, String role) {
        var tag = copy(p);
        tag.putBoolean("doll/" + role, true);
        p.setAttached(DATA, tag);
    }

    private static void discover(Player p, Rule rule) {
        if (p.level().isClientSide
                || !RoleLifecycle.active(rule.design())
                || known(p, rule.design())
                || p.isSpectator()
                || !p.isAlive()) {
            return;
        }
        learn(p, rule.design());
        p.displayClientMessage(
                Component.translatable(
                        Bapp.ID + ".sew.found", Bapp.PLUSHIES.get(rule.design()).getDescription()),
                false);
    }

    static void press(Player p, Item base, boolean music) {
        press(p, base, music, null);
    }

    static void press(Player p, Item base, boolean music, PlushEntity doll) {
        for (var rule : rules.values()) {
            if (Bapp.PLUSHIES.get(rule.base()) == base
                    && switch (rule.trigger()) {
                        case "event" ->
                                rule.event().action().equals("press")
                                        && rule.event().matches(p, music, doll);
                        case "press" -> rule.press().matches(p, music);
                        case "dance" -> music;
                        case "snow" -> p.isInPowderSnow;
                        case "offhand" -> p.getOffhandItem().is(rule.item());
                        default -> false;
                    }) {
                discover(p, rule);
            }
        }
    }

    public static void explosion(ServerLevel world, Vec3 center) {
        for (var p : world.players()) {
            explosionAt(p, p.distanceToSqr(center));
        }
    }

    static void explosionAt(Player p, double distanceSquared) {
        for (var rule : rules.values()) {
            if (rule.trigger().equals("explosion")
                    || rule.event() != null && rule.event().action().equals("explosion")) {
                if (distanceSquared <= rule.amount() * rule.amount()
                        && p.isHolding(Bapp.PLUSHIES.get(rule.base()))
                        && (rule.event() == null || rule.event().matches(p, false))) {
                    discover(p, rule);
                }
            }
        }
    }

    static void held(Player p) {
        if (p.isSpectator() || !p.isAlive() || p.level().isClientSide) {
            return;
        }
        signal(p, p.getItemBySlot(EquipmentSlot.HEAD).getItem(), "wear", "");
        if (!(p.getMainHandItem().getItem() instanceof PlushItem)
                && !(p.getOffhandItem().getItem() instanceof PlushItem)) {
            return;
        }
        for (var rule : rules.values()) {
            var item = Bapp.PLUSHIES.get(rule.base());
            if (!p.isHolding(item) || known(p, rule.design())) {
                continue;
            }
            if (rule.event() != null
                    && rule.event()
                            .sampled(
                                    p,
                                    p.getMainHandItem().is(item)
                                            ? p.getMainHandItem()
                                            : p.getOffhandItem())) {
                discover(p, rule);
            }
            if (rule.trigger().equals("minecart") && p.getVehicle() instanceof AbstractMinecart) {
                discover(p, rule);
            }
            if (rule.trigger().equals("biomes") && p.level().hasChunkAt(p.blockPosition())) {
                p.level()
                        .getBiome(p.blockPosition())
                        .unwrapKey()
                        .ifPresent(key -> visit(p, key.location()));
            }
        }
    }

    static void visit(Player p, ResourceLocation biome) {
        for (var rule : rules.values()) {
            if (!rule.trigger().equals("biomes")
                    || !p.isHolding(Bapp.PLUSHIES.get(rule.base()))
                    || known(p, rule.design())) {
                continue;
            }
            var tag = copy(p);
            var visits = tag.getCompound(rule.design());
            String id = biome.toString();
            if (visits.contains(id)) {
                continue;
            }
            visits.putBoolean(id, true);
            tag.put(rule.design(), visits);
            p.setAttached(DATA, tag);
            if (visits.size() >= rule.amount()) {
                discover(p, rule);
            }
        }
    }
}
