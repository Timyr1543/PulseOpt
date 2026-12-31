package com.pulseopt.util;

import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

import java.util.List;

/**
 * Zero-iterator composite FormattedCharSequence backed by a flat array.
 * Eliminates List.iterator() heap allocations on every single frame of chat, tooltips, signs, and scoreboard text.
 */
public final class FastCompositeSequence implements FormattedCharSequence {
    private final FormattedCharSequence[] parts;

    public FastCompositeSequence(FormattedCharSequence[] parts) {
        this.parts = parts;
    }

    public static FormattedCharSequence fromList(List<FormattedCharSequence> list) {
        int n = list.size();
        if (n == 0) {
            return FormattedCharSequence.EMPTY;
        }
        if (n == 1) {
            FormattedCharSequence single = list.get(0);
            return single != null ? single : FormattedCharSequence.EMPTY;
        }
        FormattedCharSequence[] arr = new FormattedCharSequence[n];
        int out = 0;
        for (int i = 0; i < n; i++) {
            FormattedCharSequence seq = list.get(i);
            if (seq != null && seq != FormattedCharSequence.EMPTY) {
                arr[out++] = seq;
            }
        }
        if (out == 0) {
            return FormattedCharSequence.EMPTY;
        }
        if (out == 1) {
            return arr[0];
        }
        if (out < n) {
            FormattedCharSequence[] trimmed = new FormattedCharSequence[out];
            System.arraycopy(arr, 0, trimmed, 0, out);
            arr = trimmed;
        }
        return new FastCompositeSequence(arr);
    }

    public static FormattedCharSequence fromArray(FormattedCharSequence[] parts) {
        int n = parts.length;
        if (n == 0) {
            return FormattedCharSequence.EMPTY;
        }
        if (n == 1) {
            FormattedCharSequence single = parts[0];
            return single != null ? single : FormattedCharSequence.EMPTY;
        }
        FormattedCharSequence[] copy = new FormattedCharSequence[n];
        int out = 0;
        for (int i = 0; i < n; i++) {
            FormattedCharSequence seq = parts[i];
            if (seq != null && seq != FormattedCharSequence.EMPTY) {
                copy[out++] = seq;
            }
        }
        if (out == 0) {
            return FormattedCharSequence.EMPTY;
        }
        if (out == 1) {
            return copy[0];
        }
        if (out < n) {
            FormattedCharSequence[] trimmed = new FormattedCharSequence[out];
            System.arraycopy(copy, 0, trimmed, 0, out);
            copy = trimmed;
        }
        return new FastCompositeSequence(copy);
    }

    @Override
    public boolean accept(FormattedCharSink sink) {
        FormattedCharSequence[] arr = this.parts;
        for (int i = 0, len = arr.length; i < len; i++) {
            if (!arr[i].accept(sink)) {
                return false;
            }
        }
        return true;
    }
}
