package dev.bapp.test;

import dev.bapp.SewingRecipes.Entry;
import dev.bapp.client.jei.BondTesterGuide;
import dev.bapp.client.jei.PlushJeiPlugin;
import java.lang.reflect.Proxy;
import java.util.*;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.gametest.framework.GameTestHelper;

/** Only loaded on the isolated test server with JEI. Capture the real plugin's registrations. */
final class JeiProbe {
    static void check(GameTestHelper h) {
        var actual = new HashMap<String, List<String>>();
        var api = IRecipeRegistration.class;
        var registration =
                (IRecipeRegistration)
                        Proxy.newProxyInstance(
                                api.getClassLoader(),
                                new Class<?>[] {api},
                                (proxy, method, args) -> {
                                    if (!method.getName().equals("addRecipes"))
                                        throw new AssertionError(method);
                                    var type = (RecipeType<?>) args[0];
                                    var key = type.getUid();
                                    if (!key.getNamespace().equals(dev.bapp.Bapp.ID))
                                        throw new AssertionError(key);
                                    var entries =
                                            actual.computeIfAbsent(
                                                    key.getPath(), k -> new ArrayList<>());
                                    for (var value : (List<?>) args[1]) {
                                        if (value instanceof Entry entry)
                                            entries.add(entry.id().toString());
                                        else if (value instanceof BondTesterGuide guide) {
                                            boolean plus =
                                                    guide.id().getPath().equals("bond_test/plus");
                                            h.assertTrue(
                                                    guide.item()
                                                            .is(
                                                                    plus
                                                                            ? dev.bapp.Bapp
                                                                                    .BOND_PLUS
                                                                                    .get()
                                                                            : dev.bapp.Bapp
                                                                                    .BOND_MINUS
                                                                                    .get()),
                                                    "bond tester info item " + guide.id());
                                            h.assertTrue(
                                                    guide.increase() == plus,
                                                    "bond tester info direction " + guide.id());
                                            entries.add(guide.id().toString());
                                        } else
                                            throw new AssertionError(
                                                    "unknown JEI entry type " + value.getClass());
                                    }
                                    return null;
                                });
        new PlushJeiPlugin().registerRecipes(registration);
        if (Boolean.getBoolean("bapp.testLegacyJei")) {
            h.assertTrue(
                    !dev.bapp.client.jei.JeiFeatures.SUPPORTED && actual.isEmpty(),
                    "legacy JEI must skip all recipes");
            System.out.println("BAPP JEI legacy fallback verified");
            return;
        }
        var expected = ExpectedCatalogue.read().recipes();
        h.assertTrue(
                actual.equals(expected), "JEI registrations " + actual + " expected " + expected);
        actual.forEach((kind, ids) -> System.out.println("BAPP JEI " + kind + " " + ids.size()));
    }
}
