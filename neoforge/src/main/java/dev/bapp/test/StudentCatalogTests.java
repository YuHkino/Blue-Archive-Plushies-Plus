package dev.bapp;

import com.google.gson.*;
import com.google.gson.JsonArray;
import dev.bapp.core.VoiceSchedule;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;
import java.util.Arrays;
import java.util.stream.IntStream;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class StudentCatalogTests {
    private static JsonObject data(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @GameTest(template = "empty")
    public static void voiceSchedule(GameTestHelper h) {
        var schedule = new VoiceSchedule();
        var rng = new Random(123);
        var silent = new VoiceSchedule();
        h.assertTrue(
                !silent.encounter(0, true, false) && !silent.meal(1),
                "silent threat must suppress meals");
        silent.encounter(100, false, false);
        h.assertTrue(silent.encounter(101, true, true), "unplayable encounter consumed cooldown");
        h.assertTrue(
                schedule.encounter(0, true) && !schedule.encounter(1000, true), "repeat encounter");
        schedule.encounter(1099, false);
        h.assertTrue(
                !schedule.encounter(1100, true) && !schedule.meal(1101), "noisy boundary or meal");
        schedule.encounter(1200, false);
        h.assertTrue(schedule.encounter(1201, true), "missed re-entry");
        schedule.encounter(1301, false);
        h.assertTrue(!schedule.encounter(1302, true), "encounter cooldown");
        schedule.encounter(1500, false);
        h.assertTrue(
                schedule.meal(1501) && !schedule.meal(2100) && schedule.meal(2101),
                "meal cooldown");
        schedule.played(2800);
        h.assertTrue(!schedule.meal(2900), "global quiet time");
        for (var rate : VoiceSchedule.Rate.values()) {
            schedule = new VoiceSchedule();
            int first = 0;
            while (first <= 6000 && !schedule.idle(first, rate, rng)) {
                first += 10;
            }
            h.assertTrue(
                    switch (rate) {
                        case OFF -> first > 6000;
                        case RARE -> first >= 3600 && first <= 6000;
                        case NORMAL -> first >= 1800 && first <= 3000;
                        case FREQUENT -> first >= 600 && first <= 1200;
                    },
                    "random interval: " + rate);
            h.assertTrue(!schedule.idle(first + 10, rate, rng), "immediate repeat");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void sharedAndExclusive(GameTestHelper h) {
        var base =
                StudentCatalog.library(
                        data(
                                """
                {"version":1,"entries":[
                  {"id":"one","sound":"voice/a","category":"chat","captions":{"zh_cn":"A","ja_jp":"B"}},
                  {"id":"two","sound":"voice/b","category":"hold"}]}
                """),
                        List.of());
        var variant =
                StudentCatalog.library(
                        data(
                                """
                {"version":1,"mode":"extend","entries":[{"id":"two","remove":true},
                  {"id":"three","sound":"voice/c","category":"custom.greeting"}]}
                """),
                        base);
        h.assertTrue(
                variant.size() == 2
                        && base.getLast().id().equals("two")
                        && variant.getLast().id().equals("three")
                        && variant.getFirst().captions().get("zh_cn").equals("A")
                        && !variant.getFirst().captions().containsKey("ko_kr"),
                "unstable captions or parent mutation");
        h.assertTrue(
                StudentCatalog.library(data("{\"version\":1}"), base).isEmpty()
                        && StudentCatalog.library(null, base).equals(base),
                "empty vs absent");
        var profile =
                StudentCatalog.profile(
                        data(
                                """
                {"version":1,"sections":[{"id":"story","label":"test.story","value":"test.intro"}]}
                """),
                        StudentCatalog.Profile.EMPTY);
        h.assertTrue(
                StudentCatalog.profile(null, profile).sections().size() == 1,
                "profile inheritance");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void manifestLimits(GameTestHelper h) throws IOException {
        var pool = new com.google.gson.JsonObject();
        pool.add("chat", new JsonArray());
        h.assertTrue(StudentCatalog.pools(pool).isEmpty(), "silent pool");
        pool.getAsJsonArray("chat").add("v".repeat(192));
        h.assertTrue(StudentCatalog.pools(pool).size() == 1, "valid boundary");
        for (String path : List.of("v".repeat(193), "v".repeat(206), "a/../b", "a/./b", "a//b")) {
            pool.add("idle", new JsonArray());
            pool.getAsJsonArray("idle").add(path);
            try {
                StudentCatalog.pools(pool);
                h.fail("bad pool");
            } catch (IllegalArgumentException expected) {
            }
        }
        var bytes = new byte[131073];
        Arrays.fill(bytes, (byte) ' ');
        bytes[0] = '{';
        bytes[1] = '}';
        StudentCatalog.read(new ByteArrayInputStream(bytes, 0, 131072));
        try {
            StudentCatalog.read(new ByteArrayInputStream(bytes));
            h.fail("oversized manifest");
        } catch (IOException expected) {
        }
        for (String json :
                List.of(
                        "{\"version\":1,\"syncPools\":1}",
                        "{\"version\":1,\"mode\":\"extend\",\"entries\":[{\"id\":\"x\",\"remove\":true}]}")) {
            try {
                StudentCatalog.library(data(json), List.of());
                h.fail("invalid flag or inherited id");
            } catch (IllegalArgumentException expected) {
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void legacyLimit(GameTestHelper h) {
        var list = IntStream.range(0, 10000).mapToObj(i -> "voice/" + i).toList();
        var voices =
                StudentCatalog.legacy(
                        action -> action.equals("chat") ? list : List.of("voice/" + action));
        h.assertTrue(
                voices.size() == 30
                        && voices.stream().anyMatch(v -> v.category().equals("rescue"))
                        && voices.stream().allMatch(v -> v.captions().isEmpty()),
                "legacy cap or fabricated translation");
        h.assertTrue(
                StudentCatalog.legacy(action -> List.of("voice/shared")).size() == 1,
                "deduplicate");
        for (String bad :
                List.of(
                        "{\"version\":2}",
                        "{\"version\":1,\"entries\":[{}]}",
                        "{\"version\":1,\"entries\":[{\"id\":\"x\",\"category\":\"chat\",\"sound\":\"../x\"}]}")) {
            boolean rejected = false;
            try {
                StudentCatalog.library(data(bad), voices);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }
            h.assertTrue(rejected, "unsafe manifest");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void studentNavigation(GameTestHelper h) {
        var roster =
                new TabletRoster(new TabletItem.Progress(List.of("hina", "hoshino"), List.of()));
        h.assertTrue(
                roster.base("beena").equals("hina")
                        && !HeldBuffs.variants().containsKey("beena")
                        && roster.academy("beena").equals(roster.academy("hina")),
                "Beena identity or paper recipe changed");
        roster.filter(TabletRoster.Filter.OWNED);
        String first = roster.selected();
        roster.step(-1);
        h.assertTrue(
                roster.position() == 1
                        && roster.filteredSize() == 2
                        && !first.equals(roster.selected()),
                "filtered wrap");
        roster.step(1);
        h.assertTrue(
                first.equals(roster.selected()) && roster.base("hoshino-classic").equals("hoshino"),
                "lost base");
        h.succeed();
    }
}
