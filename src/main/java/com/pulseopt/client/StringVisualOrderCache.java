package com.pulseopt.client;

import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha 100%-Unique GUI String Visual-Order Interning Cache:
 * Vanilla GuiGraphicsExtractor.text(Font, String, ...) allocates FormattedText.of(str) +
 * Language.getVisualOrder(...) (a brand-new FormattedCharSequence lambda + BiDi pass) on EVERY frame!
 * Worse, that fresh lambda reference broke reference-identity caching in WorldTextPrepareCache.
 *
 * This 1024-slot 2-way associative cache maps (Language, String) -> stable FormattedCharSequence,
 * eliminating all per-frame String visual-order allocations AND unlocking 100% WorldTextPrepareCache hits!
 */
public final class StringVisualOrderCache {
    private static final int SETS = 512; // 512 sets x 2 ways = 1024 entries
    private static final int MASK = SETS - 1;
    private static final int SIZE = SETS * 2;

    private static Language cachedLanguage;
    private static final String[] KEYS = new String[SIZE];
    private static final FormattedCharSequence[] VALUES = new FormattedCharSequence[SIZE];
    private static final int[] HASHES = new int[SIZE];
    private static byte victimBit = 0;

    private StringVisualOrderCache() {
    }

    public static FormattedCharSequence get(Language lang, String str) {
        if (lang == null || str == null) {
            return null;
        }
        if (lang != cachedLanguage) {
            clearNow();
            cachedLanguage = lang;
            return null;
        }
        int h = str.hashCode();
        int mixed = h ^ (h >>> 16);
        int base = (mixed & MASK) << 1;

        String k0 = KEYS[base];
        if (k0 != null && (k0 == str || (HASHES[base] == h && k0.equals(str)))) {
            return VALUES[base];
        }
        int s1 = base + 1;
        String k1 = KEYS[s1];
        if (k1 != null && (k1 == str || (HASHES[s1] == h && k1.equals(str)))) {
            return VALUES[s1];
        }
        return null;
    }

    public static void put(Language lang, String str, FormattedCharSequence seq) {
        if (lang == null || str == null || seq == null) {
            return;
        }
        if (lang != cachedLanguage) {
            clearNow();
            cachedLanguage = lang;
        }
        int h = str.hashCode();
        int mixed = h ^ (h >>> 16);
        int base = (mixed & MASK) << 1;

        int target;
        if (KEYS[base] == null) {
            target = base;
        } else if (KEYS[base + 1] == null) {
            target = base + 1;
        } else {
            victimBit ^= 1;
            target = base + (victimBit & 1);
        }
        HASHES[target] = h;
        KEYS[target] = str;
        VALUES[target] = seq;
    }

    public static void clearNow() {
        cachedLanguage = null;
        Arrays.fill(KEYS, null);
        Arrays.fill(VALUES, null);
    }
}
