package com.pulseopt.client;

import java.util.Arrays;

/**
 * Zero-allocation primitive open-addressed hash table for sound deduplication.
 * v10.0 ZENITH: Uses frame-cached timestamp from AdaptiveFpsGovernor (eliminating OS currentTimeMillis()
 * syscalls on every sound call!) with safe fallback.
 */
public final class SoundDedupeCache {
    private static final int CAPACITY = 256;
    private static final int MASK = CAPACITY - 1;
    private static final long EMPTY_KEY = Long.MIN_VALUE;

    private static final long[] KEYS = new long[CAPACITY];
    private static final long[] TIMESTAMPS = new long[CAPACITY];

    static {
        Arrays.fill(KEYS, EMPTY_KEY);
    }

    private SoundDedupeCache() {
    }

    public static synchronized boolean shouldDedupe(long rawKey, int windowMs) {
        long key = (rawKey == EMPTY_KEY) ? (rawKey ^ 0x9E3779B97F4A7C15L) : rawKey;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        if (now <= 0L) {
            now = System.currentTimeMillis();
        }

        int idx = mixIndex(key);
        int oldestSlot = idx;
        long oldestTime = Long.MAX_VALUE;

        for (int probe = 0; probe < 8; probe++) {
            int slot = (idx + probe) & MASK;
            long existingKey = KEYS[slot];
            if (existingKey == key) {
                long last = TIMESTAMPS[slot];
                if ((now - last) < windowMs) {
                    return true;
                }
                TIMESTAMPS[slot] = now;
                return false;
            }
            if (existingKey == EMPTY_KEY) {
                KEYS[slot] = key;
                TIMESTAMPS[slot] = now;
                return false;
            }
            long t = TIMESTAMPS[slot];
            if (t < oldestTime) {
                oldestTime = t;
                oldestSlot = slot;
            }
        }

        KEYS[oldestSlot] = key;
        TIMESTAMPS[oldestSlot] = now;
        return false;
    }

    private static int mixIndex(long key) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return ((int) h) & MASK;
    }

    public static synchronized void clear() {
        Arrays.fill(KEYS, EMPTY_KEY);
        Arrays.fill(TIMESTAMPS, 0L);
    }
}
