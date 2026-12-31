package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/64 installed mods!):
 * Replaces FeatureRenderDispatcher$PhaseSubmitGrouper.acceptFeatureGroup()'s Collection.iterator()
 * allocation during submit validation with a zero-allocation indexed loop for RandomAccess Lists
 * (100% of SimpleFeatureRenderPhase ArrayList groups every frame!).
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.FeatureRenderDispatcher$PhaseSubmitGrouper")
public abstract class PhaseSubmitGrouperFastMixin {
    @Shadow
    @Final
    private List<SubmitNode> allSubmits;

    @Shadow
    private <S extends SubmitNode> void addOrExtendGroup(
            FeatureRendererType<S> type, boolean strictlyOrdered, int from, int to
    ) {
        throw new AssertionError();
    }

    @WrapMethod(method = "acceptFeatureGroup")
    private <S extends SubmitNode> void pulseopt$zeroAllocAcceptFeatureGroup(
            FeatureRendererType<S> type,
            Collection<S> submits,
            boolean strictlyOrdered,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || !(submits instanceof List<S> list) || !(submits instanceof RandomAccess)) {
            original.call(type, submits, strictlyOrdered);
            return;
        }
        int n = list.size();
        if (n == 0) {
            return;
        }
        for (int i = 0; i < n; i++) {
            S submit = list.get(i);
            if (submit.featureType() != type) {
                throw new IllegalArgumentException(submit + " does not match " + type);
            }
        }
        int from = this.allSubmits.size();
        this.allSubmits.addAll(list);
        this.addOrExtendGroup(type, strictlyOrdered, from, this.allSubmits.size() - 1);
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
