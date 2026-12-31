package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.submit.BatchableSubmit;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/65 installed mods!):
 * 1. Tracks pulseopt$nonEmpty boolean so FeatureSubmits.isEmpty() runs in O(1) without allocating
 *    HashMap$ValueIterator on batches.values().iterator() twice per frame per active feature!
 * 2. Fronts BatchableSubmit addition with a 1-slot MRU (lastBatchKey -> lastBatchList) and avoids
 *    computeIfAbsent() lambda overhead on every batched submit!
 * 3. Fast-exits clear() when batches.isEmpty(), skipping batches.values().removeIf(lambda)!
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase$FeatureSubmits")
public abstract class SimpleFeatureSubmitsFastMixin<Submit extends SubmitNode> {
    @Shadow
    @Final
    private List<Submit> unbatched;

    @Shadow
    @Final
    private Map<Object, List<Submit>> batches;

    @Unique
    private boolean pulseopt$nonEmpty;
    @Unique
    private Object pulseopt$lastBatchKey;
    @Unique
    private List<Submit> pulseopt$lastBatchList;

    @WrapMethod(method = "add")
    private void pulseopt$fastAddSubmit(Submit submit, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            this.pulseopt$nonEmpty = true;
            this.pulseopt$lastBatchKey = null;
            this.pulseopt$lastBatchList = null;
            original.call(submit);
            return;
        }
        this.pulseopt$nonEmpty = true;
        Object key = (submit instanceof BatchableSubmit batchable) ? batchable.batchKey() : null;
        if (key == null) {
            this.unbatched.add(submit);
            return;
        }
        if (key == this.pulseopt$lastBatchKey && this.pulseopt$lastBatchList != null) {
            this.pulseopt$lastBatchList.add(submit);
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        List<Submit> bucket = this.batches.get(key);
        if (bucket == null) {
            bucket = new ArrayList<>(8);
            this.batches.put(key, bucket);
        }
        bucket.add(submit);
        this.pulseopt$lastBatchKey = key;
        this.pulseopt$lastBatchList = bucket;
    }

    @WrapMethod(method = "isEmpty")
    private boolean pulseopt$o1FeatureSubmitsIsEmpty(Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            return !this.pulseopt$nonEmpty;
        }
        return original.call();
    }

    @WrapMethod(method = "clear")
    private void pulseopt$fastClearFeatureSubmits(Operation<Void> original) {
        this.pulseopt$nonEmpty = false;
        this.pulseopt$lastBatchKey = null;
        this.pulseopt$lastBatchList = null;
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && this.batches.isEmpty()) {
            this.unbatched.clear();
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        original.call();
    }
}
