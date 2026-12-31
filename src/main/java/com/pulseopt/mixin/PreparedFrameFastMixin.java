package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/64 installed mods!):
 * 1. Short-circuits FeatureRenderDispatcher$PreparedFrame.executePhase() in O(1) when a phase has zero
 *    groups (8-10 of the 12 render phases on most frames!), skipping Profiler.get() + List.of().iterator().
 * 2. Short-circuits empty clearGroups() collections inside PreparedFrame.close() before removeIf().
 */
@Mixin(FeatureRenderDispatcher.PreparedFrame.class)
public abstract class PreparedFrameFastMixin {
    @Shadow
    @Final
    private Map<FeatureRenderPhase<?>, List<?>> groupsByPhase;

    @Inject(method = "executePhase", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipEmptyPhaseExecute(
            FeatureRenderPhase<?> phase, FeatureFrameContext ctx, CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            List<?> groups = this.groupsByPhase.get(phase);
            if (groups == null || groups.isEmpty()) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                ci.cancel();
            }
        }
    }

    @Inject(method = "clearGroups", at = @At("HEAD"), cancellable = true)
    private static void pulseopt$skipEmptyClearGroups(Collection<?> groups, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && (groups == null || groups.isEmpty())) {
            ci.cancel();
        }
    }
}
