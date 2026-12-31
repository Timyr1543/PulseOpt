package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererMap;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/64 installed mods!):
 * Vanilla FeatureRendererMap.values() runs 3x every render pass (beginPrepare, finishPrepare, close) and
 * allocates Arrays.asList(renderers) + Guava Iterables.filter() + AbstractIterator + null-slot scanning
 * on EVERY SINGLE CALL even though renderers are only registered once at startup!
 * Caches a compact ArrayList of non-null renderers (invalidated on put()), cutting 9+ allocations per pass!
 */
@Mixin(FeatureRendererMap.class)
public abstract class FeatureRendererMapFastMixin {
    @Shadow
    private FeatureRenderer<?>[] renderers;

    @Unique
    private ArrayList<FeatureRenderer<?>> pulseopt$compactValues;

    @Inject(method = "put", at = @At("TAIL"))
    private void pulseopt$invalidateCompactValues(
            FeatureRendererType<?> type, FeatureRenderer<?> renderer, CallbackInfo ci
    ) {
        this.pulseopt$compactValues = null;
    }

    @WrapMethod(method = "values")
    private Iterable<FeatureRenderer<?>> pulseopt$fastCompactValues(
            Operation<Iterable<FeatureRenderer<?>>> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            return original.call();
        }
        ArrayList<FeatureRenderer<?>> cached = this.pulseopt$compactValues;
        if (cached == null) {
            FeatureRenderer<?>[] arr = this.renderers;
            cached = new ArrayList<>(arr.length);
            for (int i = 0; i < arr.length; i++) {
                FeatureRenderer<?> r = arr[i];
                if (r != null) {
                    cached.add(r);
                }
            }
            this.pulseopt$compactValues = cached;
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
        return cached;
    }
}
