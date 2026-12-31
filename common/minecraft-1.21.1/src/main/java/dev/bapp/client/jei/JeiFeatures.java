package dev.bapp.client.jei;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;

/** Resolved once, only by an optional viewer entry point. No JEI types on the common classpath. */
public final class JeiFeatures {
    private JeiFeatures() {}

    public static final boolean SUPPORTED = check();

    private static Class<?> api(String name) throws ClassNotFoundException {
        return Class.forName("mezz.jei.api." + name, false, JeiFeatures.class.getClassLoader());
    }

    private static boolean check() {
        try {
            var layout = api("gui.builder.IRecipeLayoutBuilder");
            var slot = api("gui.builder.IRecipeSlotBuilder");
            // Inspect exact signatures only. Enumerating category methods loads client-only input
            // classes.
            var lookup = MethodHandles.publicLookup();
            var positioned = MethodType.methodType(slot, int.class, int.class);
            lookup.findVirtual(layout, "addInputSlot", positioned);
            lookup.findVirtual(layout, "addOutputSlot", positioned);
            lookup.findVirtual(slot, "setStandardSlotBackground", MethodType.methodType(slot));
            lookup.findVirtual(slot, "setOutputSlotBackground", MethodType.methodType(slot));
            lookup.findVirtual(
                    slot,
                    "addRichTooltipCallback",
                    MethodType.methodType(
                            slot, api("gui.ingredient.IRecipeSlotRichTooltipCallback")));
            try {
                var background =
                        lookup.findVirtual(
                                api("recipe.category.IRecipeCategory"),
                                "getBackground",
                                MethodType.methodType(api("gui.drawable.IDrawable")));
                if (Modifier.isAbstract(lookup.revealDirect(background).getModifiers())) {
                    LogUtils.getLogger()
                            .warn(
                                    "BAPP skipped JEI integration: legacy category background required");
                    return false;
                }
            } catch (NoSuchMethodException removed) {
                // Modern categories provide width and height directly.
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException incompatible) {
            LogUtils.getLogger().warn("BAPP skipped JEI integration: {}", incompatible.toString());
            return false;
        }
    }
}
