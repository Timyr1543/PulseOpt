package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/65 installed mods!):
 * Vanilla MovingBlockFeatureRenderer.buildGroup() allocates a brand-new ModelBlockRenderer
 * (plus BlockModelLighter, ObjectArrayLists, IntArrayList, MutableBlockPos, QuadInstance, and RandomSource —
 * 8+ heap objects/arrays!) on EVERY frame whenever pistons move blocks!
 * Reusing the cached Render-thread ModelBlockRenderer eliminates 100% of these per-frame allocations.
 */
@Mixin(MovingBlockFeatureRenderer.class)
public abstract class MovingBlockFeatureRendererFastMixin {
    @Unique
    private ModelBlockRenderer pulseopt$cachedModelRenderer;
    @Unique
    private boolean pulseopt$cachedAo;
    @Unique
    private boolean pulseopt$cachedCull;
    @Unique
    private BlockColors pulseopt$cachedBlockColors;

    @WrapOperation(
            method = "buildGroup",
            at = @At(
                    value = "NEW",
                    target = "(ZZLnet/minecraft/client/color/block/BlockColors;)Lnet/minecraft/client/renderer/block/ModelBlockRenderer;"
            )
    )
    private ModelBlockRenderer pulseopt$reuseMovingBlockModelRenderer(
            boolean ambientOcclusion,
            boolean cull,
            BlockColors blockColors,
            Operation<ModelBlockRenderer> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            ModelBlockRenderer cached = this.pulseopt$cachedModelRenderer;
            if (cached != null
                    && this.pulseopt$cachedAo == ambientOcclusion
                    && this.pulseopt$cachedCull == cull
                    && this.pulseopt$cachedBlockColors == blockColors) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return cached;
            }
            ModelBlockRenderer created = original.call(ambientOcclusion, cull, blockColors);
            this.pulseopt$cachedModelRenderer = created;
            this.pulseopt$cachedAo = ambientOcclusion;
            this.pulseopt$cachedCull = cull;
            this.pulseopt$cachedBlockColors = blockColors;
            return created;
        }
        return original.call(ambientOcclusion, cull, blockColors);
    }
}
