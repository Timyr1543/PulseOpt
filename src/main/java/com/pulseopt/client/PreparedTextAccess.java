package com.pulseopt.client;

/**
 * Clean duck interface implemented by Font$PreparedTextBuilder (via PreparedTextBuilderFastMixin)
 * so 3D world-text caching skips obfuscated (§k) strings without blocking their per-frame scramble animation.
 */
public interface PreparedTextAccess {
    boolean pulseopt$hasObfuscated();
}
