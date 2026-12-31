package dev.bapp.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;

/** Optional public Iris v0 API. Never link Iris classes on the vanilla path. */
final class IrisCompat {
    private record Api(Object instance, Method active, Method shadow) {}

    private static Api api = discover();

    private static Api discover() {
        try {
            var type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return new Api(
                    type.getMethod("getInstance").invoke(null),
                    type.getMethod("isShaderPackInUse"),
                    type.getMethod("isRenderingShadowPass"));
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            return fallback(ex);
        }
    }

    private static Api fallback(Throwable ex) {
        LogUtils.getLogger().warn("Iris API unavailable, using normal plush translucency", ex);
        return null;
    }

    enum Stage {
        VANILLA,
        WORLD,
        SHADOW
    }

    static Stage stage() {
        if (api != null) {
            try {
                if (Boolean.TRUE.equals(api.shadow.invoke(api.instance))) {
                    return Stage.SHADOW;
                }
                if (Boolean.TRUE.equals(api.active.invoke(api.instance))) {
                    return Stage.WORLD;
                }
            } catch (ReflectiveOperationException | LinkageError ex) {
                api = fallback(ex);
            }
        }
        return Stage.VANILLA;
    }
}
