package com.pulseopt.util;

import net.minecraft.nbt.StringTag;

/**
 * Lock-free 512-slot intern cache for immutable short NBT StringTag instances (1..48 chars).
 * Thread-safe via benign-race reference reads/writes on immutable StringTag records (safe across
 * Netty I/O, chunk I/O, integrated server, and client threads!).
 */
public final class StringTagCache {
    private static final int SIZE = 512;
    private static final int MASK = SIZE - 1;
    public static final int MAX_LEN = 48;

    private static final StringTag[] TABLE = new StringTag[SIZE];

    private StringTagCache() {
    }

    public static StringTag get(String value) {
        int h = value.hashCode();
        int idx = (h ^ (h >>> 16)) & MASK;
        StringTag existing = TABLE[idx];
        if (existing != null && existing.value().equals(value)) {
            return existing;
        }
        return null;
    }

    public static void put(String value, StringTag tag) {
        int h = value.hashCode();
        int idx = (h ^ (h >>> 16)) & MASK;
        TABLE[idx] = tag;
    }
}
