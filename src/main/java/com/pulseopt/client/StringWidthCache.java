package com.pulseopt.client;

import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha+ Zero-Allocation String (1024-Slot), FormattedText (512-Slot) & FormattedCharSequence (512-Slot) Width Cache.
 * - FormattedText & FormattedCharSequence caches use O(1) identity lookup (System.identityHashCode + ==) + 500ms TTL:
 *   zero recursive Component.hashCode()/equals() walks AND safe against in-place MutableComponent edits!
 * - Auto-invalidated on FontManager resource-pack reload, Force Unicode Font option change, or disconnect.
 */
public final class StringWidthCache {
    public static final float MISS = -1.0F;
    private static final int CAP = 1024;
    private static final int MASK = CAP - 1;
    private static final int FT_CAP = 512;
    private static final int FT_MASK = FT_CAP - 1;
    private static final int MAX_LEN = 128;
    private static final long FT_TTL_MS = 500L;

    private static volatile int globalGeneration = 1;

    private final String[] keys = new String[CAP];
    private final float[] values = new float[CAP];

    private final FormattedText[] ftKeys = new FormattedText[FT_CAP];
    private final float[] ftValues = new float[FT_CAP];
    private final long[] ftTimes = new long[FT_CAP];

    private final FormattedCharSequence[] seqKeys = new FormattedCharSequence[FT_CAP];
    private final float[] seqValues = new float[FT_CAP];
    private final long[] seqTimes = new long[FT_CAP];

    private int lastGeneration = 0;

    public static void invalidateAll() {
        globalGeneration++;
    }

    private void checkGeneration() {
        int gen = globalGeneration;
        if (this.lastGeneration != gen) {
            Arrays.fill(this.keys, null);
            Arrays.fill(this.ftKeys, null);
            Arrays.fill(this.seqKeys, null);
            this.lastGeneration = gen;
        }
    }

    public float get(String text) {
        if (text == null || text.length() > MAX_LEN) {
            return MISS;
        }
        checkGeneration();
        int idx = mix(text.hashCode()) & MASK;
        String k0 = this.keys[idx];
        if (k0 != null && (k0 == text || k0.equals(text))) {
            return this.values[idx];
        }
        int idx1 = (idx + 1) & MASK;
        String k1 = this.keys[idx1];
        if (k1 != null && (k1 == text || k1.equals(text))) {
            return this.values[idx1];
        }
        return MISS;
    }

    public void put(String text, float width) {
        if (text == null || text.length() > MAX_LEN || width < 0.0F) {
            return;
        }
        checkGeneration();
        int idx = mix(text.hashCode()) & MASK;
        String k0 = this.keys[idx];
        if (k0 == null || k0 == text || k0.equals(text)) {
            this.keys[idx] = text;
            this.values[idx] = width;
            return;
        }
        int idx1 = (idx + 1) & MASK;
        this.keys[idx1] = text;
        this.values[idx1] = width;
    }

    public float getFormatted(FormattedText text) {
        if (text == null) {
            return MISS;
        }
        checkGeneration();
        int idx = mix(System.identityHashCode(text)) & FT_MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        if (this.ftKeys[idx] == text && (now - this.ftTimes[idx]) < FT_TTL_MS) {
            return this.ftValues[idx];
        }
        int idx1 = (idx + 1) & FT_MASK;
        if (this.ftKeys[idx1] == text && (now - this.ftTimes[idx1]) < FT_TTL_MS) {
            return this.ftValues[idx1];
        }
        return MISS;
    }

    public void putFormatted(FormattedText text, float width) {
        if (text == null || width < 0.0F) {
            return;
        }
        checkGeneration();
        int idx = mix(System.identityHashCode(text)) & FT_MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        FormattedText k0 = this.ftKeys[idx];
        if (k0 == null || k0 == text || (now - this.ftTimes[idx]) >= FT_TTL_MS) {
            this.ftKeys[idx] = text;
            this.ftValues[idx] = width;
            this.ftTimes[idx] = now;
            return;
        }
        int idx1 = (idx + 1) & FT_MASK;
        this.ftKeys[idx1] = text;
        this.ftValues[idx1] = width;
        this.ftTimes[idx1] = now;
    }

    public float getSeq(FormattedCharSequence seq) {
        if (seq == null) {
            return MISS;
        }
        checkGeneration();
        int idx = mix(System.identityHashCode(seq)) & FT_MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        if (this.seqKeys[idx] == seq && (now - this.seqTimes[idx]) < FT_TTL_MS) {
            return this.seqValues[idx];
        }
        int idx1 = (idx + 1) & FT_MASK;
        if (this.seqKeys[idx1] == seq && (now - this.seqTimes[idx1]) < FT_TTL_MS) {
            return this.seqValues[idx1];
        }
        return MISS;
    }

    public void putSeq(FormattedCharSequence seq, float width) {
        if (seq == null || width < 0.0F) {
            return;
        }
        checkGeneration();
        int idx = mix(System.identityHashCode(seq)) & FT_MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        FormattedCharSequence k0 = this.seqKeys[idx];
        if (k0 == null || k0 == seq || (now - this.seqTimes[idx]) >= FT_TTL_MS) {
            this.seqKeys[idx] = seq;
            this.seqValues[idx] = width;
            this.seqTimes[idx] = now;
            return;
        }
        int idx1 = (idx + 1) & FT_MASK;
        this.seqKeys[idx1] = seq;
        this.seqValues[idx1] = width;
        this.seqTimes[idx1] = now;
    }

    private static int mix(int h) {
        h ^= (h >>> 16);
        h *= 0x85EBCA6B;
        h ^= (h >>> 13);
        return h;
    }
}
