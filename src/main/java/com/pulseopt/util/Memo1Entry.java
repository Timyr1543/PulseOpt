package com.pulseopt.util;

/**
 * Immutable lock-free MRU entry for UtilMemoizeFunctionFastMixin (Util$10).
 * All fields are final so JVM safe-publication guarantees thread-safety with zero locks.
 */
public final class Memo1Entry {
    public final Object key;
    public final Object value;

    public Memo1Entry(Object key, Object value) {
        this.key = key;
        this.value = value;
    }
}
