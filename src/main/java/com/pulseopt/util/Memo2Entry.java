package com.pulseopt.util;

/**
 * Immutable lock-free MRU entry for UtilMemoizeBiFunctionFastMixin (Util$11).
 * All fields are final so JVM safe-publication guarantees thread-safety with zero locks.
 */
public final class Memo2Entry {
    public final Object first;
    public final Object second;
    public final Object value;

    public Memo2Entry(Object first, Object second, Object value) {
        this.first = first;
        this.second = second;
        this.value = value;
    }
}
