package com.pulseopt.client;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;

import java.util.Arrays;
import java.util.List;

/**
 * PulseOpt 0.2.0-alpha Zero-Re-Shaping PreparedText Cache (512 Nametags + 512 GUI Strings):
 * - 3D NameTag cache uses O(1) reference identity (System.identityHashCode + ==) with a 500ms self-healing TTL:
 *   zero recursive Component.hashCode()/equals() tree walks on every frame, AND immune to in-place MutableComponent edits!
 * - GUI String cache caches Font.prepareText(String, ...) (deferred automatically when ZakoOpt/Lomka is installed).
 * - Automatically skips obfuscated (§k) text and releases all references immediately on clearNow().
 */
public final class PreparedTextCache {
    private static final int CAP = 512;
    private static final int MASK = CAP - 1;
    private static final int MAX_STR_LEN = 96;
    private static final long NT_TTL_MS = 500L;

    private static volatile int globalGeneration = 1;

    // 512-slot 3D NameTag / Hologram cache (render-thread only, O(1) identity-keyed)
    private static final Font[] NT_FONT = new Font[CAP];
    private static final Component[] NT_TEXT = new Component[CAP];
    private static final int[] NT_X = new int[CAP];
    private static final int[] NT_Y = new int[CAP];
    private static final int[] NT_COL = new int[CAP];
    private static final int[] NT_BG = new int[CAP];
    private static final long[] NT_TIME = new long[CAP];
    private static final Font.PreparedText[] NT_VAL = new Font.PreparedText[CAP];
    private static int ntLastGen = 0;

    // 512-slot GUI / HUD String cache (render-thread only)
    private static final Font[] STR_FONT = new Font[CAP];
    private static final String[] STR_TEXT = new String[CAP];
    private static final int[] STR_X = new int[CAP];
    private static final int[] STR_Y = new int[CAP];
    private static final int[] STR_COL = new int[CAP];
    private static final int[] STR_BG = new int[CAP];
    private static final boolean[] STR_SHADOW = new boolean[CAP];
    private static final Font.PreparedText[] STR_VAL = new Font.PreparedText[CAP];
    private static int strLastGen = 0;

    private PreparedTextCache() {
    }

    public static int getGeneration() {
        return globalGeneration;
    }

    public static void invalidateAll() {
        globalGeneration++;
    }

    public static void clearNow() {
        int gen = ++globalGeneration;
        Arrays.fill(NT_FONT, null);
        Arrays.fill(NT_TEXT, null);
        Arrays.fill(NT_VAL, null);
        ntLastGen = gen;

        Arrays.fill(STR_FONT, null);
        Arrays.fill(STR_TEXT, null);
        Arrays.fill(STR_VAL, null);
        strLastGen = gen;
    }

    private static void checkNtGen() {
        int gen = globalGeneration;
        if (ntLastGen != gen) {
            Arrays.fill(NT_FONT, null);
            Arrays.fill(NT_TEXT, null);
            Arrays.fill(NT_VAL, null);
            ntLastGen = gen;
        }
    }

    private static void checkStrGen() {
        int gen = globalGeneration;
        if (strLastGen != gen) {
            Arrays.fill(STR_FONT, null);
            Arrays.fill(STR_TEXT, null);
            Arrays.fill(STR_VAL, null);
            strLastGen = gen;
        }
    }

    public static boolean containsObfuscated(Component comp) {
        if (comp == null) {
            return false;
        }
        Style style = comp.getStyle();
        if (style != null && style.isObfuscated()) {
            return true;
        }
        if (comp.getContents() instanceof PlainTextContents plain && containsObfuscated(plain.text())) {
            return true;
        }
        List<Component> siblings = comp.getSiblings();
        for (int i = 0, len = siblings.size(); i < len; i++) {
            if (containsObfuscated(siblings.get(i))) {
                return true;
            }
        }
        return false;
    }

    public static boolean containsObfuscated(String text) {
        if (text == null) {
            return false;
        }
        int idx = text.indexOf('\u00A7');
        while (idx >= 0 && idx + 1 < text.length()) {
            char next = text.charAt(idx + 1);
            if (next == 'k' || next == 'K') {
                return true;
            }
            idx = text.indexOf('\u00A7', idx + 2);
        }
        return false;
    }

    public static Font.PreparedText getNameTag(Font font, Component text, float x, float y, int color, int bgColor) {
        if (font == null || text == null) {
            return null;
        }
        checkNtGen();
        int xb = Float.floatToRawIntBits(x);
        int yb = Float.floatToRawIntBits(y);
        int idx = hashNt(font, text, xb, yb, color, bgColor) & MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        Font f0 = NT_FONT[idx];
        if (f0 == null) {
            return null;
        }
        if (f0 == font && NT_TEXT[idx] == text && NT_X[idx] == xb && NT_Y[idx] == yb
                && NT_COL[idx] == color && NT_BG[idx] == bgColor && (now - NT_TIME[idx]) < NT_TTL_MS) {
            return NT_VAL[idx];
        }
        int slot1 = (idx + 1) & MASK;
        if (NT_FONT[slot1] == font && NT_TEXT[slot1] == text && NT_X[slot1] == xb && NT_Y[slot1] == yb
                && NT_COL[slot1] == color && NT_BG[slot1] == bgColor && (now - NT_TIME[slot1]) < NT_TTL_MS) {
            return NT_VAL[slot1];
        }
        return null;
    }

    public static void putNameTag(Font font, Component text, float x, float y, int color, int bgColor, Font.PreparedText prepared) {
        if (font == null || text == null || prepared == null || containsObfuscated(text)) {
            return;
        }
        checkNtGen();
        int xb = Float.floatToRawIntBits(x);
        int yb = Float.floatToRawIntBits(y);
        int idx = hashNt(font, text, xb, yb, color, bgColor) & MASK;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        int slot = idx;
        if (NT_FONT[idx] != null && (now - NT_TIME[idx]) < NT_TTL_MS && NT_TEXT[idx] != text) {
            int slot1 = (idx + 1) & MASK;
            if (NT_FONT[slot1] == null || (now - NT_TIME[slot1]) >= NT_TTL_MS || NT_TEXT[slot1] == text) {
                slot = slot1;
            }
        }
        NT_FONT[slot] = font;
        NT_TEXT[slot] = text;
        NT_X[slot] = xb;
        NT_Y[slot] = yb;
        NT_COL[slot] = color;
        NT_BG[slot] = bgColor;
        NT_TIME[slot] = now;
        NT_VAL[slot] = prepared;
    }

    public static Font.PreparedText getString(Font font, String text, float x, float y, int color, boolean shadow, int bgColor) {
        if (font == null || text == null || text.length() > MAX_STR_LEN) {
            return null;
        }
        checkStrGen();
        int xb = Float.floatToRawIntBits(x);
        int yb = Float.floatToRawIntBits(y);
        int idx = hashStr(font, text, xb, yb, color, shadow, bgColor) & MASK;

        Font f0 = STR_FONT[idx];
        if (f0 == null) {
            return null;
        }
        if (f0 == font && STR_X[idx] == xb && STR_Y[idx] == yb
                && STR_COL[idx] == color && STR_BG[idx] == bgColor && STR_SHADOW[idx] == shadow) {
            String t = STR_TEXT[idx];
            if (t == text || t.equals(text)) {
                return STR_VAL[idx];
            }
        }
        int slot1 = (idx + 1) & MASK;
        if (STR_FONT[slot1] == font && STR_X[slot1] == xb && STR_Y[slot1] == yb
                && STR_COL[slot1] == color && STR_BG[slot1] == bgColor && STR_SHADOW[slot1] == shadow) {
            String t = STR_TEXT[slot1];
            if (t == text || t.equals(text)) {
                return STR_VAL[slot1];
            }
        }
        return null;
    }

    public static void putString(Font font, String text, float x, float y, int color, boolean shadow, int bgColor, Font.PreparedText prepared) {
        if (font == null || text == null || prepared == null || text.length() > MAX_STR_LEN || containsObfuscated(text)) {
            return;
        }
        checkStrGen();
        int xb = Float.floatToRawIntBits(x);
        int yb = Float.floatToRawIntBits(y);
        int idx = hashStr(font, text, xb, yb, color, shadow, bgColor) & MASK;

        int slot = idx;
        if (STR_FONT[idx] != null) {
            int slot1 = (idx + 1) & MASK;
            if (STR_FONT[slot1] == null) {
                slot = slot1;
            }
        }
        STR_FONT[slot] = font;
        STR_TEXT[slot] = text;
        STR_X[slot] = xb;
        STR_Y[slot] = yb;
        STR_COL[slot] = color;
        STR_BG[slot] = bgColor;
        STR_SHADOW[slot] = shadow;
        STR_VAL[slot] = prepared;
    }

    private static int hashNt(Font font, Component text, int xb, int yb, int color, int bgColor) {
        int h = System.identityHashCode(font) * 31 + System.identityHashCode(text);
        h = h * 31 + xb;
        h = h * 31 + yb;
        h = h * 31 + color;
        h = h * 31 + bgColor;
        h ^= (h >>> 16);
        return h;
    }

    private static int hashStr(Font font, String text, int xb, int yb, int color, boolean shadow, int bgColor) {
        int h = System.identityHashCode(font) * 31 + text.hashCode();
        h = h * 31 + xb;
        h = h * 31 + yb;
        h = h * 31 + color;
        h = h * 31 + bgColor;
        if (shadow) h ^= 0x9E3779B9;
        h ^= (h >>> 16);
        return h;
    }
}
