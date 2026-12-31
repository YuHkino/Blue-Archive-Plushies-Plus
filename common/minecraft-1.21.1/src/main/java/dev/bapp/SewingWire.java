package dev.bapp;

import dev.bapp.SewingCosts.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Item;

/** Both targets use the same resolved item lists and counts, with distinct packet envelopes. */
final class SewingWire {
    private SewingWire() {}

    private static Need readNeed(RegistryFriendlyByteBuf b) {
        int n = b.readVarInt();
        if (n < 1 || n > 1024) {
            throw new IllegalArgumentException("Ingredient size");
        }
        var values = new ArrayList<Item>();
        for (int i = 0; i < n; i++) {
            values.add(Item.byId(b.readVarInt()));
        }
        return new Need(values, b.readVarInt());
    }

    private static void writeCost(RegistryFriendlyByteBuf b, Cost cost) {
        for (var need : cost.needs()) {
            b.writeVarInt(need.options().size());
            for (var item : need.options()) {
                b.writeVarInt(Item.getId(item));
            }
            b.writeVarInt(need.count());
        }
    }

    private static Cost readCost(RegistryFriendlyByteBuf b) {
        return new Cost(readNeed(b), readNeed(b));
    }

    static void write(RegistryFriendlyByteBuf b, Book book) {
        writeCost(b, book.standard());
        b.writeVarInt(book.overrides().size());
        book.overrides()
                .forEach(
                        (id, cost) -> {
                            b.writeUtf(id, Bapp.MAX_ID_LENGTH);
                            writeCost(b, cost);
                        });
    }

    static Book read(RegistryFriendlyByteBuf b) {
        var standard = readCost(b);
        var map = new LinkedHashMap<String, Cost>();
        int count = b.readVarInt();
        if (count < 0 || count > Bapp.MAX_DESIGNS) {
            throw new IllegalArgumentException("Override count");
        }
        for (int i = 0; i < count; i++) {
            var id = b.readUtf(Bapp.MAX_ID_LENGTH);
            if (!Bapp.PLUSHIES.containsKey(id) || map.put(id, readCost(b)) != null) {
                throw new IllegalArgumentException("Invalid override " + id);
            }
        }
        return new Book(standard, map);
    }
}
