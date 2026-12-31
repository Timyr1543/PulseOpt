package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/65 installed mods!):
 * SubmitNodeCollection holds 12 SimpleFeatureRenderPhase instances (solid, shadows, nameTags, texts,
 * shapeOutlines, translucentCustomGeometry, gizmos, breakingOverlay, waterMask, afterTerrain, alwaysOnTop, outline).
 * Most of them are empty on any given frame, yet isEmpty() scans the entire submitsByFeature[] array on every frame!
 * Tracking a single boolean flag makes empty-phase checks O(1) (1 boolean load!).
 */
@Mixin(SimpleFeatureRenderPhase.class)
public abstract class SimpleFeatureRenderPhaseFastMixin {
    @Unique
    private boolean pulseopt$hasSubmits;

    @Inject(method = "submit", at = @At("HEAD"))
    private void pulseopt$markNonEmpty(SubmitNode node, CallbackInfo ci) {
        this.pulseopt$hasSubmits = true;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void pulseopt$markCleared(CallbackInfo ci) {
        this.pulseopt$hasSubmits = false;
    }

    @WrapMethod(method = "isEmpty")
    private boolean pulseopt$fastO1IsEmpty(Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && !this.pulseopt$hasSubmits) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return true;
        }
        return original.call();
    }
}
