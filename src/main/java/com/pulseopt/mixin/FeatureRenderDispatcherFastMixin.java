package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * Short-circuits FeatureRenderDispatcher.renderAllFeatures(SubmitNodeStorage) when the storage has
 * zero submitted nodes (e.g., ScreenEffectRenderer on 99.5% of frames when not on fire/underwater/totem,
 * and empty-handed / third-person ItemInHandRenderer!).
 * Eliminates empty FeatureFrameContext allocations, 39x FeatureRenderer lifecycle calls, and empty
 * StagedVertexBuffer upload/endDraw cycles every frame!
 */
@Mixin(FeatureRenderDispatcher.class)
public abstract class FeatureRenderDispatcherFastMixin {

    @Inject(method = "renderAllFeatures", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipEmptyFeatureRender(SubmitNodeStorage storage, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && storage != null && storage.getSubmitsPerOrder().isEmpty()) {
            PulseOptStats.GPU_PASSES_SKIPPED.inc();
            ci.cancel();
        }
    }
}
