package dev.bapp.client;

import com.google.gson.JsonParser;
import dev.bapp.Bapp;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ModelEvent;

/** The offline importer partitions faces. Only stable IDs survive resource reloads. */
final class PlushMaterials {
    enum Pass {
        TRANSLUCENT
    }

    record Layer(Pass pass, ModelResourceLocation model) {}

    private static final Map<ResourceLocation, List<Layer>> EXTRA = load();

    private static Map<ResourceLocation, List<Layer>> load() {
        var result = new HashMap<ResourceLocation, List<Layer>>();
        try (var input =
                        Objects.requireNonNull(
                                Bapp.class.getResourceAsStream("/bapp/materials.json"));
                var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader)
                    .getAsJsonObject()
                    .entrySet()
                    .forEach(
                            entry -> {
                                var id =
                                        ResourceLocation.fromNamespaceAndPath(
                                                Bapp.ID, entry.getKey());
                                var layers = new ArrayList<Layer>();
                                for (String key : entry.getValue().getAsJsonObject().keySet()) {
                                    var pass = Pass.valueOf(key.toUpperCase(Locale.ROOT));
                                    var model =
                                            id.withPath("block/layers/" + id.getPath() + "/" + key);
                                    layers.add(
                                            new Layer(
                                                    pass,
                                                    new ModelResourceLocation(
                                                            model, "bapp_layer")));
                                }
                                result.put(id, List.copyOf(layers));
                            });
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return Map.copyOf(result);
    }

    static void register(ModelEvent.RegisterAdditional event) {
        EXTRA.values().forEach(layers -> layers.forEach(layer -> event.register(layer.model())));
    }

    static List<Layer> layers(ResourceLocation id) {
        return EXTRA.getOrDefault(id, List.of());
    }
}
