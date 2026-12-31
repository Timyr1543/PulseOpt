package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.ReusableOutlineEdgeConsumer;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.ShapeOutlineFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/24 companion mods!):
 * Eliminates per-frame Vector3f, List.iterator(), and capturing DoubleLineConsumer lambda allocations
 * inside ShapeOutlineFeatureRenderer.buildGroup() when rendering block selection outlines.
 */
@Mixin(ShapeOutlineFeatureRenderer.class)
public abstract class ShapeOutlineFeatureRendererFastMixin extends RenderTypeFeatureRenderer<ShapeOutlineFeatureRenderer.Submit> {
    @Unique
    private final ReusableOutlineEdgeConsumer pulseopt$edgeConsumer = new ReusableOutlineEdgeConsumer();

    @WrapMethod(method = "buildGroup")
    private void pulseopt$zeroAllocOutlineBuildGroup(
            FeatureFrameContext context,
            List<ShapeOutlineFeatureRenderer.Submit> submits,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(context, submits);
            return;
        }
        int n = submits.size();
        if (n == 0) {
            return;
        }
        ReusableOutlineEdgeConsumer edge = this.pulseopt$edgeConsumer;
        try {
            for (int i = 0; i < n; i++) {
                ShapeOutlineFeatureRenderer.Submit s = submits.get(i);
                VertexConsumer vc = this.getVertexBuilder(s.renderType());
                edge.set(vc, s.pose(), s.color(), s.width());
                s.shape().forAllEdges(edge);
            }
        } finally {
            edge.clear();
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
