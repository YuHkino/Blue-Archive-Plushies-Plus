package dev.bapp;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class VariantTests {
    private static VariantEvent event(String fields) {
        return VariantEvent.parse(
                JsonParser.parseString("{\"trigger\":\"event\"," + fields + "}").getAsJsonObject());
    }

    @GameTest(template = "empty")
    public static void rideEvent(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ride = event("\"action\":\"ride\",\"value\":\"minecart\"");
        h.assertTrue(!ride.sampled(p, ItemStack.EMPTY), "on foot");
        p.startRiding(EntityType.MINECART.create(h.getLevel()), true);
        h.assertTrue(ride.sampled(p, ItemStack.EMPTY), "parked cart");
        h.assertTrue(
                !event("\"action\":\"ride\",\"value\":\"boat\"").sampled(p, ItemStack.EMPTY),
                "wrong vehicle");
        p.stopRiding();
        var boat = EntityType.CHEST_BOAT.create(h.getLevel());
        boat.setVariant(Boat.Type.BAMBOO);
        p.startRiding(boat, true);
        h.assertTrue(
                event("\"action\":\"ride\",\"value\":\"chest_raft\"").sampled(p, ItemStack.EMPTY),
                "bamboo");
        h.assertTrue(
                !event("\"action\":\"ride\",\"value\":\"chest_boat\"").sampled(p, ItemStack.EMPTY),
                "not wood");
        p.stopRiding();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void filters(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(h.absolutePos(BlockPos.ZERO).getCenter());
        String press = "\"action\":\"press\",\"match\":\"all\",\"conditions\":";
        var a = event(press + "{\"music\":true,\"offhand\":\"minecraft:map\"}");
        var b = event(press + "{\"offhand\":\"minecraft:map\",\"music\":true}");
        h.assertTrue(a.equals(b) && !a.matches(p, true), "order or missing catalyst");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        h.assertTrue(a.matches(p, true) && !a.matches(p, false), "music");
        h.assertTrue(
                event(
                                press.replace("all", "any")
                                        + "{\"music\":true,\"offhand\":\"minecraft:map\"}")
                        .matches(p, false),
                "any");
        var sky =
                event(
                        "\"action\":\"hold\",\"match\":\"all\",\"conditions\":{\"min_y\":-2048,\"max_light\":15}");
        h.assertTrue(sky.sampled(p, ItemStack.EMPTY), "world filters");
        for (String invalid :
                new String[] {
                    "{\"music\":false}",
                    "{\"moon\":9}",
                    "{\"min_y\":2,\"max_y\":1}",
                    "{\"offhand\":\"minecraft:mr10_missing\"}",
                    "{\"driver\":true}"
                }) {
            try {
                event(press + invalid);
                h.fail("accepted " + invalid);
            } catch (IllegalArgumentException expected) {
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void customPress(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var row =
                JsonParser.parseString(
                                """
            {"trigger":"press","match":"all","conditions":["offhand","music"],"item":"minecraft:map"}
            """)
                        .getAsJsonObject();
        var all = VariantUnlocks.pressRule(row);
        row.addProperty("match", "any");
        var any = VariantUnlocks.pressRule(row);
        h.assertTrue(
                !all.matches(p, true) && any.matches(p, true) && !any.matches(p, false),
                "music only");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        h.assertTrue(
                all.matches(p, true)
                        && !all.matches(p, false)
                        && any.matches(p, false)
                        && p.getOffhandItem().getCount() == 1,
                "offhand all/any");
        row.getAsJsonArray("conditions").add("music");
        try {
            VariantUnlocks.pressRule(row);
            h.fail("duplicate condition accepted");
        } catch (IllegalArgumentException expected) {
            h.succeed();
        }
    }

    @GameTest(template = "empty")
    public static void unlocks(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        for (String base : new String[] {"ayane", "mutsuki", "koyuki"}) {
            VariantUnlocks.press(p, base, false);
        }
        h.assertTrue(
                !Patterns.known(p, "ayane-ii")
                        && !Patterns.known(p, "mutsuki-ii")
                        && !Patterns.known(p, "koyuki-ice"),
                "missing condition");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MAP));
        VariantUnlocks.press(p, "ayane", false);
        h.assertTrue(Patterns.known(p, "ayane-ii") && p.getOffhandItem().is(Items.MAP), "map");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FIREWORK_ROCKET));
        VariantUnlocks.press(p, "mutsuki", false);
        p.isInPowderSnow = true;
        VariantUnlocks.press(p, "koyuki", false);
        h.assertTrue(
                Patterns.known(p, "koyuki-ice") && Patterns.known(p, "mutsuki-ii"),
                "snow or rocket");
        var aru = new ItemStack(Bapp.PLUSHIES.get("aru").get());
        VariantUnlocks.held(p, aru, 65);
        h.assertTrue(!Patterns.known(p, "aru-shocked"), "outside radius");
        VariantUnlocks.held(p, aru, 64);
        h.assertTrue(Patterns.known(p, "aru-shocked"), "radius");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("yuuka").get()));
        VariantUnlocks.tick(p);
        h.assertTrue(!Patterns.known(p, "yuuka-motors"), "on foot");
        p.startRiding(EntityType.MINECART.create(h.getLevel()), true);
        VariantUnlocks.tick(p);
        p.stopRiding();
        h.assertTrue(Patterns.known(p, "yuuka-motors"), "minecart");
        String id = "hoshino-wandering";
        for (String key : new String[] {"plains", "forest", "forest"}) {
            VariantUnlocks.visit(p, id, ResourceLocation.withDefaultNamespace(key));
        }
        h.assertTrue(!Patterns.known(p, id), "duplicate biome");
        VariantUnlocks.visit(p, id, ResourceLocation.withDefaultNamespace("desert"));
        h.assertTrue(
                Patterns.known(p, id)
                        && !Patterns.data(p).contains("biomes/" + id)
                        && !Patterns.known(p, "hoshino-classic"),
                "travel");
        Patterns.discover(p, "beena");
        h.assertTrue(!Patterns.known(p, "beena") && !VariantUnlocks.special("beena"), "paper only");
        Patterns.learn(p, "beena");
        h.assertTrue(
                Patterns.known(p, "beena")
                        && !Patterns.known(h.makeMockPlayer(GameType.SURVIVAL), id),
                "player isolation");
        h.succeed();
    }
}
