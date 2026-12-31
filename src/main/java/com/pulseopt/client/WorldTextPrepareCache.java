package com.pulseopt.client;

import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha 100%-Unique 2048-Slot 2-Way Associative 3D & GUI PreparedText Cache:
 * Caches immutable Font.PreparedText objects produced inside TextFeatureRenderer.buildGroup()
 * (3D Signs, 8x Glowing Sign outlines, TextDisplay holograms) AND GuiTextRenderState.ensurePrepared()
 * (all Component & StringVisualOrderCache-interned GUI/HUD/Menu/Chat/Scoreboard strings).
 * Skips obfuscated (§k) texts via PreparedTextAccess, and clears instantly on font/resource reload & disconnect.
 */
public final class WorldTextPrepareCache {
    private static final int SETS = 1024; // 1024 sets x 2 ways = 2048 slots
    private static final int MASK = SETS - 1;
    private static final int SIZE = SETS * 2;
    private static final long TTL_MS = 5_000L;

    private static final Font[] FONTS = new Font[SIZE];
    private static final FormattedCharSequence[] SEQS = new FormattedCharSequence[SIZE];
    private static final float[] XS = new float[SIZE];
    private static final float[] YS = new float[SIZE];
    private static final int[] COLORS = new int[SIZE];
    private static final int[] BGS = new int[SIZE];
    private static final byte[] MODES = new byte[SIZE]; // 1 = normal, 2 = shadow, 3 = 8x outline
    private static final long[] STAMPS = new long[SIZE];
    private static final Font.PreparedText[] VALUES = new Font.PreparedText[SIZE];

    private WorldTextPrepareCache() {
    }

    private static int baseSlot(Font font, FormattedCharSequence seq, float x, float y, int color, int bg, byte mode) {
        int h = System.identityHashCode(seq);
        h = 31 * h + System.identityHashCode(font);
        h = 31 * h + Float.floatToRawIntBits(x);
        h = 31 * h + Float.floatToRawIntBits(y);
        h = 31 * h + color;
        h = 31 * h + bg;
        h = 31 * h + mode;
        h ^= (h >>> 16);
        return (h & MASK) << 1;
    }

    private static boolean matches(
            int idx, Font font, FormattedCharSequence seq, float x, float y, int color, int bg, byte mode
    ) {
        return SEQS[idx] == seq
                && FONTS[idx] == font
                && XS[idx] == x
                && YS[idx] == y
                && COLORS[idx] == color
                && BGS[idx] == bg
                && MODES[idx] == mode;
    }

    public static Font.PreparedText get(
            Font font, FormattedCharSequence seq, float x, float y, int color, int bg, byte mode
    ) {
        int base = baseSlot(font, seq, x, y, color, bg, mode);
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        Font.PreparedText v0 = VALUES[base];
        if (v0 != null && matches(base, font, seq, x, y, color, bg, mode)) {
            if ((now - STAMPS[base]) <= TTL_MS) {
                STAMPS[base] = now;
                return v0;
            }
            VALUES[base] = null;
            SEQS[base] = null;
            FONTS[base] = null;
        }

        int s1 = base + 1;
        Font.PreparedText v1 = VALUES[s1];
        if (v1 != null && matches(s1, font, seq, x, y, color, bg, mode)) {
            if ((now - STAMPS[s1]) <= TTL_MS) {
                STAMPS[s1] = now;
                return v1;
            }
            VALUES[s1] = null;
            SEQS[s1] = null;
            FONTS[s1] = null;
        }
        return null;
    }

    public static void put(
            Font font, FormattedCharSequence seq, float x, float y, int color, int bg, byte mode,
            Font.PreparedText prepared
    ) {
        if (prepared == null) {
            return;
        }
        if (prepared instanceof PreparedTextAccess access && access.pulseopt$hasObfuscated()) {
            return;
        }
        int base = baseSlot(font, seq, x, y, color, bg, mode);
        int s1 = base + 1;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        int idx;
        if (VALUES[base] == null || matches(base, font, seq, x, y, color, bg, mode) || (now - STAMPS[base]) > TTL_MS) {
            idx = base;
        } else if (VALUES[s1] == null || matches(s1, font, seq, x, y, color, bg, mode) || (now - STAMPS[s1]) > TTL_MS) {
            idx = s1;
        } else {
            idx = (STAMPS[base] <= STAMPS[s1]) ? base : s1;
        }

        FONTS[idx] = font;
        SEQS[idx] = seq;
        XS[idx] = x;
        YS[idx] = y;
        COLORS[idx] = color;
        BGS[idx] = bg;
        MODES[idx] = mode;
        STAMPS[idx] = now;
        VALUES[idx] = prepared;
    }

    public static void clearNow() {
        Arrays.fill(VALUES, null);
        Arrays.fill(SEQS, null);
        Arrays.fill(FONTS, null);
    }
}
