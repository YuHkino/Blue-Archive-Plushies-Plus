package dev.bapp;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Module 3. Parse once, never interpret arbitrary expressions or modify player history. */
record VariantEvent(
        String action, String value, boolean all, SortedMap<String, String> conditions) {
    private static final JsonObject SPEC = spec();

    private static JsonObject spec() {
        try (var in =
                        Objects.requireNonNull(
                                VariantEvent.class.getResourceAsStream(
                                        "/bapp/unlock_events.json"));
                var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void check(boolean ok, String key) {
        if (!ok) {
            throw new IllegalArgumentException("Invalid variant event: " + key);
        }
    }

    private static String parameter(JsonObject field, JsonElement raw, String key) {
        check(raw != null && raw.isJsonPrimitive(), key);
        var p = raw.getAsJsonPrimitive();
        var s = p.getAsString();
        String kind = field.get("type").getAsString();
        switch (kind) {
            case "integer" ->
                    check(
                            p.isNumber()
                                    && s.matches("0|-?[1-9][0-9]*")
                                    && Integer.parseInt(s) >= field.get("minimum").getAsInt()
                                    && Integer.parseInt(s) <= field.get("maximum").getAsInt(),
                            key);
            case "enum" -> check(p.isString() && field.getAsJsonArray("values").contains(p), key);
            case "flag" -> check(p.isBoolean() && p.getAsBoolean(), key);
            case "dimension", "biome", "biome_tag" ->
                    check(p.isString() && s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), key);
            case "item", "block", "entity" -> {
                check(
                        p.isString()
                                && s.matches("minecraft:[a-z0-9_.-]+")
                                && !s.equals("minecraft:air"),
                        key);
                var id = ResourceLocation.parse(s);
                check(
                        switch (kind) {
                            case "item" -> BuiltInRegistries.ITEM.containsKey(id);
                            case "block" -> BuiltInRegistries.BLOCK.containsKey(id);
                            default -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
                        },
                        key);
            }
            default -> throw new IllegalArgumentException(kind);
        }
        return s;
    }

    static VariantEvent parse(JsonObject row) {
        check(
                new JsonPrimitive("event").equals(row.get("trigger"))
                        && row.get("action") instanceof JsonPrimitive a
                        && a.isString(),
                "action");
        String action = row.get("action").getAsString();
        var spec = SPEC.getAsJsonObject("actions").getAsJsonObject(action);
        check(spec != null, action);
        var fields = new HashSet<>(List.of("trigger", "action"));
        String value = "";
        if (spec.has("value")) {
            fields.add("value");
            value = parameter(spec.getAsJsonObject("value"), row.get("value"), action);
        }
        var filters = new TreeMap<String, String>();
        boolean all = true;
        if (row.has("conditions")) {
            fields.add("conditions");
            fields.add("match");
            check(
                    row.has("match") && SPEC.getAsJsonArray("match").contains(row.get("match")),
                    "match");
            all = row.get("match").getAsString().equals("all");
            check(row.get("conditions").isJsonObject(), "conditions");
            var conditions = row.getAsJsonObject("conditions");
            check(
                    conditions.size() > 0
                            && conditions.size() <= SPEC.get("maxConditions").getAsInt(),
                    "conditions");
            for (var entry : conditions.entrySet()) {
                String key = entry.getKey();
                var field = SPEC.getAsJsonObject("filters").getAsJsonObject(key);
                check(
                        field != null
                                && (!field.has("actions")
                                        || field.getAsJsonArray("actions")
                                                .contains(row.get("action"))),
                        key);
                filters.put(key, parameter(field, entry.getValue(), key));
            }
        }
        for (String unit : List.of("y", "light")) {
            String min = filters.get("min_" + unit), max = filters.get("max_" + unit);
            check(
                    min == null || max == null || Integer.parseInt(min) <= Integer.parseInt(max),
                    unit);
        }
        check(row.keySet().equals(fields), action);
        return new VariantEvent(action, value, all, Collections.unmodifiableSortedMap(filters));
    }

    private boolean riding(Entity vehicle) {
        if (vehicle == null) {
            return false;
        }
        return switch (value) {
            case "any" -> true;
            case "minecart" -> vehicle instanceof AbstractMinecart;
            case "watercraft" -> vehicle instanceof Boat;
            case "boat", "chest_boat", "raft", "chest_raft" ->
                    vehicle instanceof Boat boat
                            && (boat instanceof ChestBoat) == value.startsWith("chest_")
                            && (boat.getVariant() == Boat.Type.BAMBOO) == value.endsWith("raft");
            case "llama" ->
                    vehicle.getType() == EntityType.LLAMA
                            || vehicle.getType() == EntityType.TRADER_LLAMA;
            default ->
                    BuiltInRegistries.ENTITY_TYPE
                            .getKey(vehicle.getType())
                            .equals(ResourceLocation.withDefaultNamespace(value));
        };
    }

    boolean sampled(Player p, ItemStack stack) {
        boolean active =
                switch (action) {
                    case "hold" -> true;
                    case "bond" -> Bapp.bondAtLeast(p, stack, Integer.parseInt(value));
                    case "ride" -> riding(p.getVehicle());
                    case "swim" -> p.isSwimming();
                    case "dive" -> p.isUnderWater();
                    case "glide" -> p.isFallFlying();
                    case "sprint" -> p.isSprinting();
                    case "crouch" -> p.isShiftKeyDown();
                    case "climb" -> p.onClimbable();
                    case "burning" -> p.isOnFire();
                    case "freezing" -> p.getTicksFrozen() > 0;
                    case "levitating" -> p.hasEffect(MobEffects.LEVITATION);
                    default -> false;
                };
        return active && matches(p, false);
    }

    boolean matches(Player p, boolean music) {
        return matches(p, music, null);
    }

    boolean matches(Player p, boolean music, PlushEntity doll) {
        var world = p.level();
        var pos = p.blockPosition();
        for (var entry : conditions.entrySet()) {
            String v = entry.getValue();
            boolean pass =
                    switch (entry.getKey()) {
                        case "time" -> {
                            long t = Math.floorMod(world.getDayTime(), 24000L);
                            yield switch (v) {
                                case "day" -> world.isDay();
                                case "night" -> world.isNight();
                                case "dawn" -> t >= 23000 || t < 1000;
                                case "dusk" -> t >= 11500 && t < 13500;
                                case "midnight" -> t >= 17500 && t < 18500;
                                default -> throw new IllegalStateException(v);
                            };
                        }
                        case "weather" ->
                                switch (v) {
                                    case "clear" -> !world.isRaining();
                                    case "thunder" -> world.isThundering();
                                    case "rain" -> world.hasChunkAt(pos) && world.isRainingAt(pos);
                                    case "snow" ->
                                            world.isRaining()
                                                    && world.hasChunkAt(pos)
                                                    && world.canSeeSky(pos)
                                                    && world.getHeight(
                                                                    Heightmap.Types.MOTION_BLOCKING,
                                                                    pos.getX(),
                                                                    pos.getZ())
                                                            <= pos.getY()
                                                    && world.getBiome(pos)
                                                                    .value()
                                                                    .getPrecipitationAt(pos)
                                                            == Biome.Precipitation.SNOW;
                                    default -> throw new IllegalStateException(v);
                                };
                        case "moon" -> world.getMoonPhase() == Integer.parseInt(v);
                        case "sky" ->
                                world.hasChunkAt(pos) && world.canSeeSky(pos) == v.equals("open");
                        case "min_y" -> pos.getY() >= Integer.parseInt(v);
                        case "max_y" -> pos.getY() <= Integer.parseInt(v);
                        case "min_light" ->
                                world.hasChunkAt(pos)
                                        && world.getMaxLocalRawBrightness(pos)
                                                >= Integer.parseInt(v);
                        case "max_light" ->
                                world.hasChunkAt(pos)
                                        && world.getMaxLocalRawBrightness(pos)
                                                <= Integer.parseInt(v);
                        case "fluid" -> v.equals("water") ? p.isInWater() : p.isInLava();
                        case "powder" -> p.isInPowderSnow;
                        case "below" ->
                                world.hasChunkAt(pos)
                                        && world.getBlockState(pos.below())
                                                .is(
                                                        BuiltInRegistries.BLOCK.get(
                                                                ResourceLocation.parse(v)));
                        case "biome" ->
                                world.hasChunkAt(pos)
                                        && world.getBiome(pos).is(ResourceLocation.parse(v));
                        case "biome_tag" ->
                                world.hasChunkAt(pos)
                                        && world.getBiome(pos)
                                                .is(
                                                        TagKey.create(
                                                                Registries.BIOME,
                                                                ResourceLocation.parse(v)));
                        case "dimension" -> world.dimension().location().toString().equals(v);
                        case "moving" ->
                                p.getVehicle() != null
                                        && p.getVehicle().getDeltaMovement().horizontalDistanceSqr()
                                                > 0.0001;
                        case "driver" ->
                                p.getVehicle() != null
                                        && p.getVehicle().getControllingPassenger() == p;
                        case "passenger" ->
                                p.getVehicle() != null && p.getVehicle().getPassengers().size() > 1;
                        case "neighbor" -> {
                            boolean found = false;
                            if (doll != null) {
                                for (var dir : Direction.Plane.HORIZONTAL) {
                                    var at = doll.getBlockPos().relative(dir);
                                    if (world.hasChunkAt(at)
                                            && world.getBlockEntity(at) instanceof PlushEntity other
                                            && !other.target().equals(doll.target())) {
                                        found = true;
                                        break;
                                    }
                                }
                            }
                            yield found;
                        }
                        case "pinned" -> doll != null && Bapp.pinned(doll);
                        case "disc" ->
                                music && doll != null && Music.disc(world, doll.getBlockPos(), v);
                        case "music" -> music;
                        case "offhand" ->
                                p.getOffhandItem()
                                        .is(BuiltInRegistries.ITEM.get(ResourceLocation.parse(v)));
                        default -> throw new IllegalStateException(entry.getKey());
                    };
            if (pass != all) {
                return !all;
            }
        }
        return all;
    }

    private static Component label(String key, Object... args) {
        return Component.translatable(Bapp.ID + ".unlock." + key, args);
    }

    private static Object display(JsonObject field, String value) {
        if (field == null) {
            return "";
        }
        return switch (field.get("type").getAsString()) {
            case "enum" -> label("option." + value);
            case "item" ->
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse(value)).getDescription();
            case "block" -> BuiltInRegistries.BLOCK.get(ResourceLocation.parse(value)).getName();
            case "entity" ->
                    BuiltInRegistries.ENTITY_TYPE
                            .get(ResourceLocation.parse(value))
                            .getDescription();
            case "biome" ->
                    Component.translatableWithFallback(
                            ResourceLocation.parse(value).toLanguageKey("biome"), value);
            default -> value;
        };
    }

    Component hint(Component base) {
        var spec = SPEC.getAsJsonObject("actions").getAsJsonObject(action);
        var result = base.copy().append(" · ");
        if (spec.get("source").getAsString().equals("held") && !action.equals("hold")) {
            result.append(label("held")).append(" · ");
        }
        result.append(label("action." + action, display(spec.getAsJsonObject("value"), value)));
        if (!conditions.isEmpty()) {
            result.append(" · ").append(label(all ? "all" : "any"));
            boolean first = true;
            for (var entry : conditions.entrySet()) {
                if (!first) {
                    result.append(all ? " + " : " / ");
                }
                var field = SPEC.getAsJsonObject("filters").getAsJsonObject(entry.getKey());
                result.append(label("filter." + entry.getKey(), display(field, entry.getValue())));
                first = false;
            }
        }
        return result;
    }
}
