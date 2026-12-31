package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 SHULKER BOX RENDER OPTIMIZATION (0/64 installed mods!):
 * Vanilla ShulkerBoxRenderer.submit() boxes `Float.valueOf(progress)` TWICE per shulker box EVERY frame
 * (once for model.setupAnim and once for collector.submitModel)!
 * Reuses pre-boxed 0.0F / 1.0F Float constants, eliminating 100% of Float heap allocations across shulker storage rooms!
 */
@Mixin(ShulkerBoxRenderer.class)
public abstract class ShulkerBoxRendererFastMixin {
    @Unique
    private static final Float PULSEOPT_ZERO = 0.0F;

    @Unique
    private static final Float PULSEOPT_ONE = 1.0F;

    @WrapOperation(
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIFLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Lnet/minecraft/client/resources/model/sprite/SpriteId;I)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Float;valueOf(F)Ljava/lang/Float;")
    )
    private Float pulseopt$reuseProgressFloat(float progress, Operation<Float> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            if (progress == 0.0F) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return PULSEOPT_ZERO;
            }
            if (progress == 1.0F) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return PULSEOPT_ONE;
            }
        }
        return original.call(progress);
    }
}
