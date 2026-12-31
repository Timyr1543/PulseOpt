package com.pulseopt.client;

import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper for ComponentRenderUtilsFastMixin (kept outside com.pulseopt.mixin to guarantee 0 mixin inner classes!).
 * 1. Direct zero-ComponentCollector line wrapping when chatColors is enabled (eliminates redundant tree visit,
 *    ComponentCollector, N x FormattedText.of wrappers, composite rebuilding, and per-line Language.getInstance()).
 * 2. Caches ELLIPSIS pixel width & shaped FormattedCharSequence for clipText().
 */
public final class ComponentWrapHelper {
    private static final FormattedCharSequence INDENT = FormattedCharSequence.codepoint(32, Style.EMPTY);

    private static Font cachedEllipsisFont;
    private static int cachedEllipsisGen = -1;
    private static int cachedEllipsisWidth;

    private static Language cachedEllipsisLang;
    private static FormattedCharSequence cachedEllipsisSeq;

    private ComponentWrapHelper() {
    }

    public static List<FormattedCharSequence> wrapDirect(FormattedText text, int maxWidth, Font font) {
        ArrayList<FormattedCharSequence> out = new ArrayList<>();
        Language lang = Language.getInstance();
        font.getSplitter().splitLines(text, maxWidth, Style.EMPTY, (line, indented) -> {
            FormattedCharSequence seq = lang.getVisualOrder(line);
            out.add(indented ? FormattedCharSequence.composite(INDENT, seq) : seq);
        });
        if (out.isEmpty()) {
            out.add(FormattedCharSequence.EMPTY);
        }
        return out;
    }

    public static FormattedCharSequence clipFast(Component text, Font font, int width) {
        int gen = PreparedTextCache.getGeneration();
        int ellipsisW;
        if (cachedEllipsisFont == font && cachedEllipsisGen == gen) {
            ellipsisW = cachedEllipsisWidth;
        } else {
            ellipsisW = font.width(CommonComponents.ELLIPSIS);
            cachedEllipsisFont = font;
            cachedEllipsisGen = gen;
            cachedEllipsisWidth = ellipsisW;
        }

        Language lang = Language.getInstance();
        FormattedCharSequence ellipsisSeq;
        if (cachedEllipsisLang == lang && cachedEllipsisSeq != null) {
            ellipsisSeq = cachedEllipsisSeq;
        } else {
            ellipsisSeq = lang.getVisualOrder(CommonComponents.ELLIPSIS);
            cachedEllipsisLang = lang;
            cachedEllipsisSeq = ellipsisSeq;
        }

        FormattedText truncated = font.substrByWidth(text, width - ellipsisW);
        FormattedCharSequence mainSeq = lang.getVisualOrder(truncated);
        return FormattedCharSequence.composite(mainSeq, ellipsisSeq);
    }

    public static void clearNow() {
        cachedEllipsisFont = null;
        cachedEllipsisGen = -1;
        cachedEllipsisLang = null;
        cachedEllipsisSeq = null;
    }
}
