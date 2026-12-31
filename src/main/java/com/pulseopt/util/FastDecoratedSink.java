package com.pulseopt.util;

import it.unimi.dsi.fastutil.ints.Int2IntFunction;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;

/**
 * Zero-boxing FormattedCharSink decorator.
 * Vanilla FormattedCharSequence.decorateOutput() calls boxed Int2IntFunction.apply(Integer.valueOf(codePoint))
 * on EVERY character; calling primitive get(int) eliminates 100% of Integer boxing allocations!
 */
public final class FastDecoratedSink implements FormattedCharSink {
    private final FormattedCharSink delegate;
    private final Int2IntFunction mapper;

    public FastDecoratedSink(FormattedCharSink delegate, Int2IntFunction mapper) {
        this.delegate = delegate;
        this.mapper = mapper;
    }

    @Override
    public boolean accept(int position, Style style, int codePoint) {
        return this.delegate.accept(position, style, this.mapper.get(codePoint));
    }
}
