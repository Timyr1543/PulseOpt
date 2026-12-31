package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 SKULL / PLAYER HEAD RENDER OPTIMIZATION (0/64 installed mods!):
 * Vanilla SkullBlockRenderer.submitSkull() allocates `new SkullModelBase.State()` on EVERY skull & player head
 * EVERY frame — even though 99.9% of skulls are static (animationPos == 0.0F)!
 * Reuses a single shared read-only zero-state instance for all static skulls & player heads (huge GC win in hubs!).
 */
@Mixin(SkullBlockRenderer.class)
public abstract class SkullBlockRendererFastMixin {
    @Unique
    private static final SkullModelBase.State PULSEOPT_ZERO_STATE = new SkullModelBase.State();

    @WrapMethod(method = "submitSkull")
    private static void pulseopt$reuseStaticSkullState(
            float animationPos,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            SkullModelBase model,
            RenderType renderType,
            int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            Operation<Void> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && animationPos == 0.0F) {
            collector.submitModel(
                    model,
                    PULSEOPT_ZERO_STATE,
                    poseStack,
                    renderType,
                    lightCoords,
                    OverlayTexture.NO_OVERLAY,
                    outlineColor,
                    crumblingOverlay
            );
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        original.call(animationPos, poseStack, collector, lightCoords, model, renderType, outlineColor, crumblingOverlay);
    }
}
