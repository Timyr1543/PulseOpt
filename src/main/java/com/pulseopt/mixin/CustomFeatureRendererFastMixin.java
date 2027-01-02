package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/65 installed mods!):
 * Eliminates ArrayList$Itr iterator allocations in CustomFeatureRenderer.buildGroup()
 * and reuses the active VertexConsumer across consecutive consolidatable RenderType submits
 * (beacon beams, custom overlays, block highlights, and entity custom geometry).
 */
@Mixin(CustomFeatureRenderer.class)
public abstract class CustomFeatureRendererFastMixin extends RenderTypeFeatureRenderer<CustomFeatureRenderer.Submit> {

    @WrapMethod(method = "buildGroup")
    private void pulseopt$zeroAllocCustomBuildGroup(
            FeatureFrameContext ctx,
            List<CustomFeatureRenderer.Submit> submits,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || FrameThresholds.irisShadersActive || submits == null) {
            original.call(ctx, submits);
            return;
        }
        int n = submits.size();
        if (n == 0) {
            return;
        }
        RenderType lastRt = null;
        VertexConsumer lastVc = null;
        for (int i = 0; i < n; i++) {
            CustomFeatureRenderer.Submit submit = submits.get(i);
            RenderType rt = submit.renderType();
            VertexConsumer vc;
            if (rt == lastRt && lastVc != null && rt != null && rt.canConsolidateConsecutiveGeometry()) {
                vc = lastVc;
                PulseOptStats.RENDER_TYPE_PREP_SAVED.inc();
            } else {
                vc = this.getVertexBuilder(rt);
                lastRt = rt;
                lastVc = vc;
            }
            submit.customGeometryRenderer().render(submit.pose(), vc);
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
