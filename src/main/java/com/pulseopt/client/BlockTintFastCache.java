package com.pulseopt.client;

import net.minecraft.world.level.ColorResolver;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha Zero-Lock Render-Thread Block-Tint Fast Cache (512 slots, 2-way associative, 500ms TTL):
 * Eliminates Object2ObjectArrayMap lookup + BlockTintCache ReentrantReadWriteLock.readLock() +
 * Long2ObjectLinkedOpenHashMap lookup on repeated foliage/grass/water particle & block-break tint queries!
 * Auto-invalidates immediately on ClientLevel.clearTintCaches(), disconnect, or /pulseopt gc.
 */
public final class BlockTintFastCache {
    public static final int MISS = Integer.MIN_VALUE;

    private static final int CAP = 512;
    private static final int MASK = CAP - 1;
    private static final long TTL_MS = 500L;

    private static final long[] POS_KEYS = new long[CAP];
    private static final ColorResolver[] RESOLVERS = new ColorResolver[CAP];
    private static final int[] COLORS = new int[CAP];
    private static final long[] TIMES = new long[CAP];
    private static final int[] GENS = new int[CAP];
    private static int generation = 1;

    private BlockTintFastCache() {
    }

    public static void invalidateAll() {
        generation++;
    }

    public static void clearNow() {
        generation++;
        Arrays.fill(RESOLVERS, null);
        Arrays.fill(GENS, 0);
    }

    public static int get(long posLong, ColorResolver resolver) {
        int gen = generation;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        int idx = mix(posLong ^ ((long) System.identityHashCode(resolver) * 0x9E3779B97F4A7C15L)) & MASK;

        if (GENS[idx] == gen && POS_KEYS[idx] == posLong && RESOLVERS[idx] == resolver
                && (now - TIMES[idx]) < TTL_MS) {
            return COLORS[idx];
        }
        int idx1 = (idx + 1) & MASK;
        if (GENS[idx1] == gen && POS_KEYS[idx1] == posLong && RESOLVERS[idx1] == resolver
                && (now - TIMES[idx1]) < TTL_MS) {
            return COLORS[idx1];
        }
        return MISS;
    }

    public static void put(long posLong, ColorResolver resolver, int color) {
        if (color == MISS) {
            return;
        }
        int gen = generation;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        int idx = mix(posLong ^ ((long) System.identityHashCode(resolver) * 0x9E3779B97F4A7C15L)) & MASK;

        int slot = idx;
        if (GENS[idx] == gen && (POS_KEYS[idx] != posLong || RESOLVERS[idx] != resolver)
                && (now - TIMES[idx]) < TTL_MS) {
            slot = (idx + 1) & MASK;
        }
        POS_KEYS[slot] = posLong;
        RESOLVERS[slot] = resolver;
        COLORS[slot] = color;
        TIMES[slot] = now;
        GENS[slot] = gen;
    }

    private static int mix(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return (int) (z ^ (z >>> 33));
    }
}
