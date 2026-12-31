package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Bond;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class BondTesterTests {
    private static ItemStack doll() {
        return new ItemStack(Bapp.PLUSHIES.get("hina").get());
    }

    private static boolean use(Player p, Item tool, boolean sneak) {
        p.setShiftKeyDown(sneak);
        var stack = new ItemStack(tool);
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var result = stack.use(p.level(), p, InteractionHand.MAIN_HAND);
        return result.getResult().consumesAction()
                && result.getObject() == stack
                && stack.getCount() == 1;
    }

    @GameTest(template = "empty")
    public static void bondTestSteps(GameTestHelper h) {
        boolean enabled = CompanionEvents.DEBUG_BOND.get(), op = CompanionEvents.DEBUG_OP.get();
        try {
            CompanionEvents.DEBUG_BOND.set(true);
            CompanionEvents.DEBUG_OP.set(false);
            var p = h.makeMockPlayer(GameType.SURVIVAL);
            var s = doll();
            Companions.adopt(p, s);
            p.setItemInHand(InteractionHand.OFF_HAND, s);
            var plus = Bapp.BOND_PLUS.get();
            var minus = Bapp.BOND_MINUS.get();
            Companions.second(p, s, Bond.Mode.HELD, 2);
            var id = Companions.id(s);
            h.assertTrue(use(p, plus, true) && use(p, minus, false), "reusable");
            var row = Companions.snapshot(p).getFirst();
            h.assertTrue(
                    row.getInt("bond") == 99 * Bond.UNIT + 4 && Bond.level(row.getInt("bond")) == 1,
                    "fractional progress");
            h.assertTrue(
                    use(p, plus, false)
                            && Bond.level(Companions.snapshot(p).getFirst().getInt("bond")) == 2,
                    "level 2");
            for (int i = 0; i < 21; i++) {
                use(p, plus, true);
            }
            var max = Companions.snapshot(p).getFirst();
            h.assertTrue(
                    max.getInt("bond") == Bond.MAX && max.getCompound("memories").contains("close"),
                    "upper bound");
            for (int i = 0; i < 21; i++) {
                use(p, minus, true);
            }
            var low = Companions.snapshot(p).getFirst();
            h.assertTrue(
                    low.getInt("bond") == 0
                            && low.getCompound("memories").equals(max.getCompound("memories"))
                            && low.getCompound("total").equals(row.getCompound("total"))
                            && low.getLong("time") == 1
                            && id.equals(Companions.id(s))
                            && p.getOffhandItem() == s,
                    "lower bound or history");
            h.succeed();
        } finally {
            CompanionEvents.DEBUG_BOND.set(enabled);
            CompanionEvents.DEBUG_OP.set(op);
        }
    }

    @GameTest(template = "empty")
    public static void bondTestTargets(GameTestHelper h) {
        boolean enabled = CompanionEvents.DEBUG_BOND.get(), op = CompanionEvents.DEBUG_OP.get();
        try {
            CompanionEvents.DEBUG_BOND.set(true);
            CompanionEvents.DEBUG_OP.set(false);
            var p = h.makeMockPlayer(GameType.CREATIVE);
            var plus = Bapp.BOND_PLUS.get();
            h.assertTrue(!use(p, plus, false), "empty offhand");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
            h.assertTrue(!use(p, plus, true), "non-plush");
            var s = doll();
            s.setCount(2);
            p.setItemInHand(InteractionHand.OFF_HAND, s);
            h.assertTrue(!use(p, plus, false) && Companions.id(s) == null, "stacked plush");
            s.setCount(1);
            Companions.adopt(p, s);
            var other = doll();
            Companions.adopt(p, other);
            h.assertTrue(use(p, plus, false), "creative use");
            var rows = Companions.snapshot(p);
            h.assertTrue(
                    rows.size() == 2
                            && rows.stream()
                                    .allMatch(
                                            r ->
                                                    r.getInt("bond")
                                                            == (Companions.id(s)
                                                                            .toString()
                                                                            .equals(
                                                                                    r.getString(
                                                                                            "fullSerial"))
                                                                    ? Bond.UNIT
                                                                    : 0)),
                    "other plush changed");
            var q = h.makeMockPlayer(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            q.setItemInHand(InteractionHand.OFF_HAND, s.copy());
            var bind = CompanionEvents.BIND;
            boolean old = bind.get();
            try {
                bind.set(true);
                h.assertTrue(
                        !use(q, plus, true)
                                && Companions.snapshot(q).isEmpty()
                                && ItemStack.matches(s, q.getOffhandItem()),
                        "bound ownership");
                bind.set(false);
                h.assertTrue(
                        Companions.adopt(q, q.getOffhandItem()),
                        "explicit second-player enrollment");
                // History is unchanged. The old holder loses the three live capabilities.
                var former =
                        rows.stream()
                                .filter(
                                        row ->
                                                Companions.id(s)
                                                        .toString()
                                                        .equals(row.getString("fullSerial")))
                                .findFirst()
                                .orElseThrow();
                for (String key : new String[] {"managed", "canRetire", "carried"}) {
                    former.putBoolean(key, false);
                }
                h.assertTrue(
                        use(q, plus, true)
                                && Companions.snapshot(q).getFirst().getInt("bond")
                                        == 100 * Bond.UNIT,
                        "second player bond");
                // Carried items sort first. After hand-off, tied timestamps fall back to random
                // UUIDs.
                var after = Companions.snapshot(p);
                h.assertTrue(after.size() == rows.size(), "former player's profile count");
                for (var expected : rows) {
                    var serial = expected.getString("fullSerial");
                    h.assertTrue(
                            after.stream()
                                    .anyMatch(
                                            row ->
                                                    serial.equals(row.getString("fullSerial"))
                                                            && expected.equals(row)),
                            "player isolation: " + serial);
                }
            } finally {
                bind.set(old);
            }
            h.succeed();
        } finally {
            CompanionEvents.DEBUG_BOND.set(enabled);
            CompanionEvents.DEBUG_OP.set(op);
        }
    }

    @GameTest(template = "empty")
    public static void bondToolPermissions(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var plush = doll();
        player.setItemInHand(InteractionHand.OFF_HAND, plush);
        boolean enabled = CompanionEvents.DEBUG_BOND.get(), op = CompanionEvents.DEBUG_OP.get();
        try {
            CompanionEvents.DEBUG_BOND.set(false);
            h.assertTrue(!use(player, Bapp.BOND_PLUS.get(), true), "disabled tool");
            CompanionEvents.DEBUG_BOND.set(true);
            CompanionEvents.DEBUG_OP.set(true);
            h.assertTrue(
                    !use(player, Bapp.BOND_PLUS.get(), false) && Companions.id(plush) == null,
                    "permission bypass");
            h.assertTrue(
                    BondTester.allowed(true, true, false, true),
                    "creative singleplayer test access");
            h.assertTrue(
                    !BondTester.allowed(true, true, false, false),
                    "dedicated server creative must not bypass permission");
            h.assertTrue(BondTester.allowed(true, true, true, false), "operator test access");
            h.assertTrue(!BondTester.allowed(false, false, true, true), "disabled test access");
        } finally {
            CompanionEvents.DEBUG_BOND.set(enabled);
            CompanionEvents.DEBUG_OP.set(op);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void bondTestSources(GameTestHelper h) {
        for (var item : new Item[] {Bapp.BOND_PLUS.get(), Bapp.BOND_MINUS.get()}) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            h.assertTrue(
                    id.toString()
                            .equals(
                                    Bapp.ID
                                            + (item == Bapp.BOND_PLUS.get()
                                                    ? ":bond_test_plus"
                                                    : ":bond_test_minus")),
                    "item id");
            for (var entry : h.getLevel().getRecipeManager().getRecipes()) {
                h.assertTrue(
                        !entry.value().getResultItem(h.getLevel().registryAccess()).is(item),
                        "unexpected recipe " + entry.id());
            }
        }
        var controller = Bapp.ACTION_CONTROLLER.get();
        h.assertTrue(
                BuiltInRegistries.ITEM
                                .getKey(controller)
                                .toString()
                                .equals(Bapp.ID + ":action_controller")
                        && controller.getDefaultMaxStackSize() == 1,
                "controller preview registration");
        boolean controllerRecipe = false;
        for (var entry : h.getLevel().getRecipeManager().getRecipes()) {
            if (entry.value().getResultItem(h.getLevel().registryAccess()).is(controller)) {
                controllerRecipe = true;
            }
        }
        h.assertTrue(controllerRecipe, "controller recipe missing");
        h.succeed();
    }
}
