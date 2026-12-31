package com.pulseopt.client;

import com.pulseopt.stats.PulseOptStats;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha Zero-Allocation, Fence-Free Entity Light Cache Engine:
 * - 1024-slot Entity packedLight cache (50ms TTL, instant miss if entity steps 1 block)
 * - Zero memory barriers on lookups, zero cache-line dirtying when telemetry is OFF!
 */
public final class LightCache {
    public static final int MISS = Integer.MIN_VALUE;

    private static final int ENT_CAP = 1024;
    private static final int ENT_MASK = ENT_CAP - 1;
    private static final long EMPTY = Long.MIN_VALUE;
    private static final long ENT_TTL_MS = 50L;

    private static final long[] ENT_KEYS = new long[ENT_CAP];
    private static final int[] ENT_VALS = new int[ENT_CAP];
    private static final long[] ENT_TS = new long[ENT_CAP];

    private static long frameTimeMs = System.currentTimeMillis();
    private static long renderHits = 0L;
    private static long renderMisses = 0L;

    static {
        Arrays.fill(ENT_KEYS, EMPTY);
    }

    private LightCache() {
    }

    public static void onFrameTick(long nowMs) {
        frameTimeMs = nowMs;
    }

    public static int getHitRatePercent() {
        long h = renderHits;
        long total = h + renderMisses;
        if (total <= 0L) {
            return 0;
        }
        return (int) Math.clamp(Math.round((h * 100.0) / total), 0L, 100L);
    }

    public static int getEntityLight(long rawKey) {
        long key = (rawKey == EMPTY) ? (rawKey ^ 0x9E3779B97F4A7C15L) : rawKey;
        int idx = mix(key) & ENT_MASK;
        long now = frameTimeMs;

        for (int p = 0; p < 4; p++) {
            int slot = (idx + p) & ENT_MASK;
            long k = ENT_KEYS[slot];
            if (k == key) {
                if ((now - ENT_TS[slot]) <= ENT_TTL_MS) {
                    if (PulseOptStats.TRACKING) {
                        renderHits++;
                    }
                    return ENT_VALS[slot];
                }
                if (PulseOptStats.TRACKING) {
                    renderMisses++;
                }
                return MISS;
            }
            if (k == EMPTY) {
                if (PulseOptStats.TRACKING) {
                    renderMisses++;
                }
                return MISS;
            }
        }
        if (PulseOptStats.TRACKING) {
            renderMisses++;
        }
        return MISS;
    }

    public static void putEntityLight(long rawKey, int packedLight) {
        long key = (rawKey == EMPTY) ? (rawKey ^ 0x9E3779B97F4A7C15L) : rawKey;
        int idx = mix(key) & ENT_MASK;
        long now = frameTimeMs;
        int oldestSlot = idx;
        long oldestTs = Long.MAX_VALUE;

        for (int p = 0; p < 4; p++) {
            int slot = (idx + p) & ENT_MASK;
            long k = ENT_KEYS[slot];
            if (k == key || k == EMPTY) {
                ENT_KEYS[slot] = key;
                ENT_VALS[slot] = packedLight;
                ENT_TS[slot] = now;
                return;
            }
            long ts = ENT_TS[slot];
            if (ts < oldestTs) {
                oldestTs = ts;
                oldestSlot = slot;
            }
        }
        ENT_KEYS[oldestSlot] = key;
        ENT_VALS[oldestSlot] = packedLight;
        ENT_TS[oldestSlot] = now;
    }

    public static void clearAll() {
        Arrays.fill(ENT_KEYS, EMPTY);
        Arrays.fill(ENT_TS, 0L);
        renderHits = 0L;
        renderMisses = 0L;
    }

    private static int mix(long key) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h;
    }
}
