package dev.bapp;

import com.google.gson.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;

/** Parse the same v1-v3 resource contract on both Minecraft 1.21.1 targets. */
final class VariantRules {
    private VariantRules() {}

    record Rule(
            String design,
            String base,
            String trigger,
            int amount,
            Item item,
            Press press,
            VariantEvent event) {}

    record Press(boolean all, List<String> conditions, Item catalyst) {
        boolean matches(Player p, boolean music) {
            for (String condition : conditions) {
                boolean match =
                        switch (condition) {
                            case "music" -> music;
                            case "snow" -> p.isInPowderSnow;
                            case "rain" -> p.level().isRainingAt(p.blockPosition());
                            case "night" -> p.level().isNight();
                            case "offhand" -> p.getOffhandItem().is(catalyst);
                            default -> throw new IllegalStateException(condition);
                        };
                if (match != all) {
                    return !all;
                }
            }
            return all;
        }

        Component hint(Component base) {
            var result =
                    Component.translatable(
                            Bapp.ID + ".unlock.press_" + (all ? "all" : "any"), base);
            for (int i = 0; i < conditions.size(); i++) {
                if (i != 0) {
                    result.append(all ? " + " : " / ");
                }
                String key = conditions.get(i);
                result.append(
                        Component.translatable(
                                Bapp.ID + ".unlock.condition." + key,
                                catalyst == null ? "" : catalyst.getDescription()));
            }
            return result;
        }
    }

    static Press pressRule(JsonObject row) {
        String mode = text(row, "match");
        if (!Set.of("all", "any").contains(mode) || !text(row, "trigger").equals("press")) {
            throw new IllegalArgumentException("Invalid press mode");
        }
        var names = new TreeSet<String>();
        for (var value : row.getAsJsonArray("conditions")) {
            if (!(value instanceof JsonPrimitive v)
                    || !v.isString()
                    || !Set.of("music", "snow", "rain", "night", "offhand")
                            .contains(v.getAsString())
                    || !names.add(v.getAsString())) {
                throw new IllegalArgumentException("Invalid press condition");
            }
        }
        boolean needsItem = names.contains("offhand");
        if (names.isEmpty() || row.size() != (needsItem ? 4 : 3)) {
            throw new IllegalArgumentException("Invalid press fields");
        }
        return new Press(mode.equals("all"), List.copyOf(names), needsItem ? vanilla(row) : null);
    }

    private static Item vanilla(JsonObject row) {
        String id = text(row, "item");
        if (!id.matches("minecraft:[a-z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid item " + id);
        }
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) {
            throw new IllegalArgumentException("Unknown vanilla item " + id);
        }
        return item;
    }

    private static String text(JsonObject row, String key) {
        if (row.get(key) instanceof JsonPrimitive v && v.isString()) {
            return v.getAsString();
        }
        throw new IllegalArgumentException("Expected string " + key);
    }

    static int number(JsonObject row, String key) {
        if (row.get(key) instanceof JsonPrimitive v
                && v.isNumber()
                && v.getAsString().matches("[1-9]|[12][0-9]|3[0-2]")) {
            return v.getAsInt();
        }
        throw new IllegalArgumentException("Expected 1..32 for " + key);
    }

    static Rule parse(String design, String base, JsonObject row, int version) {
        String kind = text(row, "trigger");
        int amount = 0;
        Item item = null;
        switch (kind) {
            case "paper", "dance", "snow", "minecart" -> {}
            case "biomes" -> amount = number(row, "count");
            case "explosion" -> amount = number(row, "radius");
            case "offhand" -> item = vanilla(row);
            case "event" -> {
                if (version != 3) {
                    throw new IllegalArgumentException("event requires v3");
                }
                var event = VariantEvent.parse(row);
                int radius =
                        event.action().equals("explosion") ? Integer.parseInt(event.value()) : 0;
                return new Rule(design, base, kind, radius, null, null, event);
            }
            case "press" -> {
                if (version < 2) {
                    throw new IllegalArgumentException("press requires v2");
                }
                var press = pressRule(row);
                return new Rule(design, base, kind, 0, press.catalyst, press, null);
            }
            default -> throw new IllegalArgumentException("Unknown trigger " + kind);
        }
        if (row.size() != (amount > 0 || item != null ? 2 : 1)) {
            throw new IllegalArgumentException("Unexpected fields " + design);
        }
        return new Rule(design, base, kind, amount, item, null, null);
    }
}
