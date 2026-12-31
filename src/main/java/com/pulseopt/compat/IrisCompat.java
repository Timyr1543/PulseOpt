package com.pulseopt.compat;

import java.lang.reflect.Method;

/**
 * Zero-hot-overhead Iris shader-pack detector:
 * Resolves IrisApi.getInstance().isShaderPackInUse() ONCE at startup when Iris is loaded,
 * and is polled ONCE per frame in FrameThresholds.update().
 * Allows RenderTypeFeatureRendererExecuteMixin's coalesced RenderPass batching to run at 100% speed
 * even when Iris is installed (with shaders OFF), while seamlessly deferring whenever a shader pack is active!
 */
public final class IrisCompat {
    private static final Object IRIS_API;
    private static final Method IS_SHADER_PACK_IN_USE;
    private static final boolean FALLBACK_ACTIVE;

    static {
        Object api = null;
        Method method = null;
        boolean fallback = false;
        if (PulseOptMixinPlugin.hasIris()) {
            try {
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Method getInstance = apiClass.getMethod("getInstance");
                api = getInstance.invoke(null);
                method = apiClass.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) {
                // Unknown Iris API version — conservatively assume shaders might be active
                fallback = true;
            }
        }
        IRIS_API = api;
        IS_SHADER_PACK_IN_USE = method;
        FALLBACK_ACTIVE = fallback;
    }

    private IrisCompat() {
    }

    public static boolean isShaderPackInUse() {
        if (IRIS_API == null || IS_SHADER_PACK_IN_USE == null) {
            return FALLBACK_ACTIVE;
        }
        try {
            return Boolean.TRUE.equals(IS_SHADER_PACK_IN_USE.invoke(IRIS_API));
        } catch (Throwable ignored) {
            return true;
        }
    }
}
