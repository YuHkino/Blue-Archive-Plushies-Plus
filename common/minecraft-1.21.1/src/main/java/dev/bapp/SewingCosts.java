package dev.bapp;

import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;

/**
 * Resolved once on the server. Exactly two needs allow a complete allocator without a general
 * solver.
 */
public final class SewingCosts {
    private SewingCosts() {}

    public record Need(List<Item> options, int count) {
        public Need {
            options = List.copyOf(options);
            if (count < 1
                    || count > 64
                    || options.isEmpty()
                    || options.size() > 1024
                    || options.contains(Items.AIR)
                    || options.stream().anyMatch(PlushItem.class::isInstance)
                    || new HashSet<>(options).size() != options.size()) {
                throw new IllegalArgumentException("Invalid sewing ingredient");
            }
        }

        public List<ItemStack> icons() {
            return options.stream().map(i -> new ItemStack(i, count)).toList();
        }

        public ItemStack sample(long ticks) {
            return new ItemStack(options.get(Math.floorMod(ticks / 24, options.size())));
        }

        private boolean matches(ItemStack s) {
            return !s.isEmpty() && options.contains(s.getItem());
        }
    }

    private static boolean expendable(ItemStack stack) {
        if (stack.has(DataComponents.BLOCK_ENTITY_DATA)
                || stack.has(DataComponents.CONTAINER_LOOT)
                || stack.has(DataComponents.BUCKET_ENTITY_DATA)
                || stack.has(DataComponents.ENTITY_DATA)) {
            return false;
        }
        var charged = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null && !charged.isEmpty()) {
            return false;
        }
        // Ignore the root, stop at the first nonempty child. Exceptions and exhausted budgets veto
        // payment.
        var probe = new StorageProbe(child -> child != stack);
        return probe.item(stack).isEmpty() && !probe.incomplete();
    }

    public record Cost(Need first, Need second) {
        public List<Need> needs() {
            return List.of(first, second);
        }

        public int[] allocate(List<ItemStack> slots) {
            return allocate(slots, 1);
        }

        private int[] allocate(List<ItemStack> slots, int copies) {
            if (copies < 1 || copies > 16) {
                return null;
            }
            int[] used = new int[slots.size()];
            int a = first.count() * copies, b = second.count() * copies;
            // Spend exclusive slots first. All remaining shared slots are interchangeable.
            for (int shared = 0; shared <= 1; shared++) {
                for (int i = 0; i < slots.size() && a + b > 0; i++) {
                    var stack = slots.get(i);
                    boolean x = first.matches(stack), y = second.matches(stack);
                    if (!(x || y) || (x && y) != (shared == 1) || !expendable(stack)) {
                        continue;
                    }
                    int takeA = x ? Math.min(a, stack.getCount()) : 0;
                    int takeB = y ? Math.min(b, stack.getCount() - takeA) : 0;
                    a -= takeA;
                    b -= takeB;
                    used[i] = takeA + takeB;
                }
            }
            return a + b == 0 ? used : null;
        }

        public boolean pay(List<ItemStack> slots, boolean consume) {
            return pay(slots, consume, 1);
        }

        public boolean pay(List<ItemStack> slots, boolean consume, int copies) {
            var plan = allocate(slots, copies);
            if (plan == null) {
                return false;
            }
            if (consume) {
                for (int i = 0; i < plan.length; i++) {
                    if (plan[i] > 0) {
                        slots.get(i).shrink(plan[i]);
                    }
                }
            }
            return true;
        }
    }

    public record Book(Cost standard, Map<String, Cost> overrides) {
        public Book {
            overrides = Map.copyOf(overrides);
        }

        public Cost forId(String id) {
            return overrides.getOrDefault(id, standard);
        }
    }

    public static final String DEFAULT =
            "{\"version\":1,\"default\":[{\"tag\":\"minecraft:wool\",\"count\":2},{\"item\":\"minecraft:string\",\"count\":4}],\"overrides\":{}}";

    private static void require(boolean ok, String what) {
        if (!ok) {
            throw new IllegalArgumentException("sewing.json: " + what);
        }
    }

    private static String unique(JsonReader in, Set<String> keys) throws IOException {
        String k = in.nextName();
        require(keys.add(k), "duplicate " + k);
        return k;
    }

    private static int integer(JsonReader in) throws IOException {
        require(in.peek() == JsonToken.NUMBER, in.getPath());
        return Integer.parseInt(in.nextString());
    }

    private static Need need(JsonReader in) throws IOException {
        in.beginObject();
        var keys = new HashSet<String>();
        int count = 0;
        String kind = null;
        ResourceLocation key = null;
        while (in.hasNext()) {
            String field = unique(in, keys);
            if (field.equals("count")) {
                count = integer(in);
            } else {
                require(
                        kind == null
                                && (field.equals("item") || field.equals("tag"))
                                && in.peek() == JsonToken.STRING,
                        in.getPath());
                kind = field;
                String id = in.nextString();
                require(id.indexOf(':') > 0, id);
                key = ResourceLocation.parse(id);
            }
        }
        in.endObject();
        require(key != null && count >= 1 && count <= 64, in.getPath());
        var items = BuiltInRegistries.ITEM;
        if (kind.equals("item")) {
            return new Need(
                    List.of(
                            items.getOptional(key)
                                    .orElseThrow(
                                            () ->
                                                    new IllegalArgumentException(
                                                            "Unknown item at " + in.getPath()))),
                    count);
        }
        var tag = TagKey.create(Registries.ITEM, key);
        var values =
                items.getTag(tag).orElseThrow(() -> new IllegalArgumentException("Missing " + tag));
        require(values.size() > 0 && values.size() <= 1024, tag.toString());
        return new Need(values.stream().map(h -> h.value()).toList(), count);
    }

    private static Cost cost(JsonReader in) throws IOException {
        in.beginArray();
        Cost cost = new Cost(need(in), need(in));
        in.endArray();
        return cost;
    }

    public static Book read(Reader source) throws IOException {
        try (var in = new JsonReader(source)) {
            in.beginObject();
            Set<String> keys = new HashSet<>(), ids = new HashSet<>();
            var overrides = new LinkedHashMap<String, Cost>();
            Cost standard = null;
            while (in.hasNext()) {
                String field = unique(in, keys);
                switch (field) {
                    case "version" -> require(integer(in) == 1, "version");
                    case "default" -> standard = cost(in);
                    case "overrides" -> {
                        in.beginObject();
                        while (in.hasNext()) {
                            var id = unique(in, ids);
                            require(Bapp.PLUSHIES.containsKey(id), "unknown design " + id);
                            overrides.put(id, cost(in));
                        }
                        in.endObject();
                    }
                    default -> throw new IllegalArgumentException("Unknown field " + field);
                }
            }
            in.endObject();
            require(
                    in.peek() == JsonToken.END_DOCUMENT && keys.size() == 3,
                    "required version/default/overrides");
            return new Book(standard, overrides);
        }
    }
}
