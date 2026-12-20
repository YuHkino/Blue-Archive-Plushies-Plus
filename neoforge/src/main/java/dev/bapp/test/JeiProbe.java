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
        var counts=new HashMap<String,Integer>();
        var api=IRecipeRegistration.class;
        var registration=(IRecipeRegistration)Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},
                (proxy,method,args) -> {
                    if (!method.getName().equals("addRecipes")) throw new AssertionError(method);
                    var type=(RecipeType<?>)args[0];
                    counts.put(type.getUid().getPath(),((List<?>)args[1]).size());
                    return null;
                });
        new PlushJeiPlugin().registerRecipes(registration);
        h.assertTrue(counts.equals(Map.of("sew",34,"upgrade",14,"charge",1)),"JEI registrations "+counts);
        System.out.println("BAPP JEI registrations "+counts);
    }
}
