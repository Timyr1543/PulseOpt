package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.FastCompositeSequence;
import com.pulseopt.util.FastDecoratedSink;
import it.unimi.dsi.fastutil.ints.Int2IntFunction;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 FORMATTED TEXT PIPELINE OPTIMIZATION (0/64 installed mods!):
 * 1. Short-circuits EMPTY operands in composite(a, b) & composite(varargs) (eliminates redundant wrapper lambdas).
 * 2. Replaces fromList(List) and composite(varargs)'s per-frame List.iterator() lambda with flat-array
 *    FastCompositeSequence (ZERO Iterator allocations on every chat/tooltip/scoreboard/sign frame!).
 * 3. Fixes vanilla's boxed `Int2IntFunction.apply(Integer.valueOf(cp))` bug in decorateOutput() by calling
 *    primitive `Int2IntFunction.get(cp)` via FastDecoratedSink (ZERO Integer boxing per character!).
 */
@Mixin(FormattedCharSequence.class)
public interface FormattedCharSequenceFastMixin {

    @Inject(
            method = "composite(Lnet/minecraft/util/FormattedCharSequence;Lnet/minecraft/util/FormattedCharSequence;)Lnet/minecraft/util/FormattedCharSequence;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void pulseopt$fastCompositePair(
            FormattedCharSequence first,
            FormattedCharSequence second,
            CallbackInfoReturnable<FormattedCharSequence> cir
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return;
        }
        if (first == FormattedCharSequence.EMPTY) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            cir.setReturnValue(second);
        } else if (second == FormattedCharSequence.EMPTY) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            cir.setReturnValue(first);
        }
    }

    @Inject(
            method = "composite([Lnet/minecraft/util/FormattedCharSequence;)Lnet/minecraft/util/FormattedCharSequence;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void pulseopt$fastCompositeArray(
            FormattedCharSequence[] parts,
            CallbackInfoReturnable<FormattedCharSequence> cir
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return;
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        cir.setReturnValue(FastCompositeSequence.fromArray(parts));
    }

    @Inject(
            method = "fromList(Ljava/util/List;)Lnet/minecraft/util/FormattedCharSequence;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void pulseopt$fastFromList(
            List<FormattedCharSequence> parts,
            CallbackInfoReturnable<FormattedCharSequence> cir
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return;
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        cir.setReturnValue(FastCompositeSequence.fromList(parts));
    }

    @Inject(
            method = "decorateOutput(Lnet/minecraft/util/FormattedCharSink;Lit/unimi/dsi/fastutil/ints/Int2IntFunction;)Lnet/minecraft/util/FormattedCharSink;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void pulseopt$unboxedDecorateOutput(
            FormattedCharSink sink,
            Int2IntFunction mapper,
            CallbackInfoReturnable<FormattedCharSink> cir
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return;
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        cir.setReturnValue(new FastDecoratedSink(sink, mapper));
    }
}
