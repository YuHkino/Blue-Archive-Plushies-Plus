package dev.bapp.test;

import dev.bapp.client.jei.PlushJeiPlugin;
import java.lang.reflect.Proxy;
import java.util.*;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.gametest.framework.GameTestHelper;

/** Only loaded on the isolated test server with JEI. Capture the real plugin's registrations. */
final class JeiProbe {
    static void check(GameTestHelper h) {
        var actual=new HashMap<String,List<String>>();
        var api=IRecipeRegistration.class;
        var registration=(IRecipeRegistration)Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},
                (proxy,method,args) -> {
                    if (!method.getName().equals("addRecipes")) throw new AssertionError(method);
                    var type=(RecipeType<?>)args[0];
                    var key=type.getUid();
                    if(!key.getNamespace().equals(dev.bapp.Bapp.ID)) throw new AssertionError(key);
                    var entries=actual.computeIfAbsent(key.getPath(),k->new ArrayList<>());
                    for(var value:(List<?>)args[1]) entries.add(((dev.bapp.SewingRecipes.Entry)value).id().toString());
                    return null;
                });
        new PlushJeiPlugin().registerRecipes(registration);
        var expected=ExpectedCatalogue.read().recipes();
        h.assertTrue(actual.equals(expected),"JEI registrations "+actual+" expected "+expected);
        actual.forEach((kind,ids)->System.out.println("BAPP JEI "+kind+" "+ids.size()));
    }
}
