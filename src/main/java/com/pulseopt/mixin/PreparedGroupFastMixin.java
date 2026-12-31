package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/64 installed mods!):
 * Vanilla FeatureRenderDispatcher$PreparedGroup.sliceUnchecked() calls allSubmits.subList(from, to + 1)
 * TWICE per active feature group every frame (once in prepare(), once in execute()), allocating 2 SubLists!
 * Returns `allSubmits` directly (0 allocs!) when the group covers the full list, and caches the SubList
 * created in prepare() for immediate reuse in execute() (cutting SubList allocations by 50-100%!).
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.FeatureRenderDispatcher$PreparedGroup")
public abstract class PreparedGroupFastMixin<Submit extends SubmitNode> {
    @Shadow
    @Final
    private int fromInclusive;

    @Shadow
    private int toInclusive;

    @Unique
    private List<SubmitNode> pulseopt$cachedSource;
    @Unique
    private int pulseopt$cachedTo = -1;
    @Unique
    private List<Submit> pulseopt$cachedSlice;

    @WrapMethod(method = "sliceUnchecked")
    @SuppressWarnings("unchecked")
    private List<Submit> pulseopt$cachePreparedGroupSlice(
            List<SubmitNode> allSubmits, Operation<List<Submit>> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && allSubmits != null) {
            int from = this.fromInclusive;
            int to = this.toInclusive;
            if (from == 0 && to + 1 == allSubmits.size()) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return (List<Submit>) allSubmits;
            }
            if (this.pulseopt$cachedSource == allSubmits && this.pulseopt$cachedTo == to && this.pulseopt$cachedSlice != null) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return this.pulseopt$cachedSlice;
            }
            List<Submit> slice = original.call(allSubmits);
            this.pulseopt$cachedSource = allSubmits;
            this.pulseopt$cachedTo = to;
            this.pulseopt$cachedSlice = slice;
            return slice;
        }
        return original.call(allSubmits);
    }
}
