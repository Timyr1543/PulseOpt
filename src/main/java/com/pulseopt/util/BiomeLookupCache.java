package com.pulseopt.util;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha Zero-Allocation 64-Slot Biome Voronoi Cache:
 * - Fast direct static RENDER_CACHE on the Render thread (ZERO ThreadLocal.get() overhead!).
 * - ThreadLocal LocalCache on all server & worker threads (100% thread-safe!).
 * - Eliminates redundant 8-corner 3D Voronoi seed math (getFiddledDistance x8) for live Level.getBiome(pos) calls.
 * - Strictly guarded by (noiseBiomeSource instanceof Level) in BiomeManagerMixin so C2ME worldgen is never touched!
 */
public final class BiomeLookupCache {
    private static final int CAP = 64;
    private static final int MASK = CAP - 1;
    private static final long EMPTY = Long.MIN_VALUE;

    private static volatile int globalGeneration = 1;
    private static volatile Thread renderThread = null;

    private static final LocalCache RENDER_CACHE = new LocalCache();
    private static final ThreadLocal<LocalCache> LOCAL = ThreadLocal.withInitial(LocalCache::new);

    private static final class LocalCache {
        final long[] keys = new long[CAP];
        @SuppressWarnings("unchecked")
        final Holder<Biome>[] values = new Holder[CAP];
        BiomeManager.NoiseBiomeSource lastSource;
        long lastSeed;
        int lastGeneration;

        LocalCache() {
            Arrays.fill(keys, EMPTY);
        }

        void validate(BiomeManager.NoiseBiomeSource source, long seed) {
            int gen = globalGeneration;
            if (this.lastSource != source || this.lastSeed != seed || this.lastGeneration != gen) {
                Arrays.fill(this.keys, EMPTY);
                Arrays.fill(this.values, null);
                this.lastSource = source;
                this.lastSeed = seed;
                this.lastGeneration = gen;
            }
        }
    }

    private BiomeLookupCache() {
    }

    public static void setRenderThread(Thread thread) {
        renderThread = thread;
    }

    public static void invalidateAll() {
        globalGeneration++;
    }

    private static LocalCache currentCache() {
        return (Thread.currentThread() == renderThread) ? RENDER_CACHE : LOCAL.get();
    }

    public static Holder<Biome> get(BiomeManager.NoiseBiomeSource source, long seed, long rawPosKey) {
        LocalCache c = currentCache();
        c.validate(source, seed);
        long key = (rawPosKey == EMPTY) ? (rawPosKey ^ 0x9E3779B97F4A7C15L) : rawPosKey;
        int slot = mix(key) & MASK;
        if (c.keys[slot] == key) {
            return c.values[slot];
        }
        int slot2 = (slot + 1) & MASK;
        if (c.keys[slot2] == key) {
            return c.values[slot2];
        }
        return null;
    }

    public static void put(BiomeManager.NoiseBiomeSource source, long seed, long rawPosKey, Holder<Biome> biome) {
        if (biome == null) {
            return;
        }
        LocalCache c = currentCache();
        c.validate(source, seed);
        long key = (rawPosKey == EMPTY) ? (rawPosKey ^ 0x9E3779B97F4A7C15L) : rawPosKey;
        int slot = mix(key) & MASK;
        if (c.keys[slot] == EMPTY || c.keys[slot] == key) {
            c.keys[slot] = key;
            c.values[slot] = biome;
            return;
        }
        int slot2 = (slot + 1) & MASK;
        c.keys[slot2] = key;
        c.values[slot2] = biome;
    }

    private static int mix(long key) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h;
    }
}
