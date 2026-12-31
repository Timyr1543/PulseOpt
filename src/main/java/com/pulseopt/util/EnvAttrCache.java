package com.pulseopt.util;

/**
 * Immutable tear-free cache record for EnvironmentAttributeSystem$ValueSampler positional frame caching.
 */
public final class EnvAttrCache {
    public record Sample(int tickId, double x, double y, double z, Object value) {
    }

    private EnvAttrCache() {
    }
}
