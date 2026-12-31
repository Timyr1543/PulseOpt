package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.StringWidthCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * PURE ENGINE 0-ALLOC / 0-BOXING (0.2.0-alpha):
 * - Uses @WrapMethod returning primitive float -> ZERO Float.valueOf() boxing, ZERO CallbackInfoReturnable!
 * - Eliminates MutableFloat + capturing lambda allocations on every StringSplitter.stringWidth() call!
 * - 1024-slot String cache + 512-slot O(1) identity-keyed FormattedText cache (zero recursive Component.hashCode!).
 */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @Shadow
    @Final
    private StringSplitter.WidthProvider widthProvider;

    @Unique
    private final StringWidthCache pulseopt$cache = new StringWidthCache();
    @Unique
    private Thread pulseopt$ownerThread;
    @Unique
    private float pulseopt$accWidth;
    @Unique
    private boolean pulseopt$inUse;
    @Unique
    private final FormattedCharSink pulseopt$sink = (index, style, codePoint) -> {
        this.pulseopt$accWidth += this.widthProvider.getWidth(codePoint, style);
        return true;
    };

    @Unique
    private boolean pulseopt$canUseFastPath() {
        Thread cur = Thread.currentThread();
        Thread owner = this.pulseopt$ownerThread;
        if (owner == null) {
            this.pulseopt$ownerThread = cur;
            owner = cur;
        }
        return owner == cur && !this.pulseopt$inUse;
    }

    @WrapMethod(method = "stringWidth(Ljava/lang/String;)F")
    private float pulseopt$fastStringWidth(String text, Operation<Float> original) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        if (!FrameThresholds.enabled || !FrameThresholds.stringWidthCache || !pulseopt$canUseFastPath()) {
            return original.call(text);
        }
        float cached = this.pulseopt$cache.get(text);
        if (cached != StringWidthCache.MISS) {
            PulseOptStats.STRING_WIDTHS_CACHED.inc();
            return cached;
        }

        this.pulseopt$inUse = true;
        this.pulseopt$accWidth = 0.0F;
        try {
            StringDecomposer.iterateFormatted(text, Style.EMPTY, this.pulseopt$sink);
            float w = this.pulseopt$accWidth;
            this.pulseopt$cache.put(text, w);
            return w;
        } finally {
            this.pulseopt$inUse = false;
        }
    }

    @WrapMethod(method = "stringWidth(Lnet/minecraft/network/chat/FormattedText;)F")
    private float pulseopt$zeroAllocFormattedTextWidth(FormattedText text, Operation<Float> original) {
        if (text == null) {
            return 0.0F;
        }
        if (!FrameThresholds.enabled || !FrameThresholds.stringWidthCache || !pulseopt$canUseFastPath()) {
            return original.call(text);
        }
        float cached = this.pulseopt$cache.getFormatted(text);
        if (cached != StringWidthCache.MISS) {
            PulseOptStats.STRING_WIDTHS_CACHED.inc();
            return cached;
        }

        this.pulseopt$inUse = true;
        this.pulseopt$accWidth = 0.0F;
        try {
            StringDecomposer.iterateFormatted(text, Style.EMPTY, this.pulseopt$sink);
            float w = this.pulseopt$accWidth;
            this.pulseopt$cache.putFormatted(text, w);
            return w;
        } finally {
            this.pulseopt$inUse = false;
        }
    }

    @WrapMethod(method = "stringWidth(Lnet/minecraft/util/FormattedCharSequence;)F")
    private float pulseopt$zeroAllocFormattedSeqWidth(FormattedCharSequence text, Operation<Float> original) {
        if (text == null) {
            return 0.0F;
        }
        if (!FrameThresholds.enabled || !FrameThresholds.stringWidthCache || !pulseopt$canUseFastPath()) {
            return original.call(text);
        }
        float cached = this.pulseopt$cache.getSeq(text);
        if (cached != StringWidthCache.MISS) {
            PulseOptStats.STRING_WIDTHS_CACHED.inc();
            return cached;
        }

        this.pulseopt$inUse = true;
        this.pulseopt$accWidth = 0.0F;
        try {
            text.accept(this.pulseopt$sink);
            float w = this.pulseopt$accWidth;
            this.pulseopt$cache.putSeq(text, w);
            return w;
        } finally {
            this.pulseopt$inUse = false;
        }
    }
}
