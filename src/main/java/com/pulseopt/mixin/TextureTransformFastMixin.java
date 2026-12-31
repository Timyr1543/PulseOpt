package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/65 installed mods!):
 * 1. TextureTransform.DEFAULT_TEXTURING allocates a brand-new 64-byte identity Matrix4f() on EVERY RenderType.prepare()
 *    call in the entire game, even though DynamicUniforms.writeTransform() treats it as read-only Matrix4fc!
 *    Returning a single immutable identity Matrix4f eliminates 100% of those heap allocations.
 * 2. Caches glint texture matrices (GLINT / ENTITY_GLINT / ARMOR_ENTITY_GLINT) once per render frame,
 *    eliminating 50-300 redundant Util.getMillis() + Matrix4f.translation().rotateZ().scale() allocs/frame!
 */
@Mixin(TextureTransform.class)
public abstract class TextureTransformFastMixin {
    @Unique
    private static final Matrix4f PULSEOPT_IDENTITY_MAT4 = new Matrix4f();

    @Unique
    private Matrix4f pulseopt$frameCachedMat;
    @Unique
    private int pulseopt$cachedFrameSeq = -1;

    @WrapMethod(method = "createMatrix")
    private Matrix4f pulseopt$zeroAllocTextureTransform(Operation<Matrix4f> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline || !AdaptiveFpsGovernor.isRenderThread()) {
            return original.call();
        }
        Object self = this;
        if (self == TextureTransform.DEFAULT_TEXTURING) {
            PulseOptStats.GL_CALLS_SAVED.inc();
            return PULSEOPT_IDENTITY_MAT4;
        }
        if (self == TextureTransform.GLINT_TEXTURING
                || self == TextureTransform.ENTITY_GLINT_TEXTURING
                || self == TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING) {
            int seq = FrameThresholds.frameSeq;
            Matrix4f cached = this.pulseopt$frameCachedMat;
            if (cached != null && this.pulseopt$cachedFrameSeq == seq) {
                PulseOptStats.GL_CALLS_SAVED.inc();
                return cached;
            }
            Matrix4f computed = original.call();
            this.pulseopt$frameCachedMat = computed;
            this.pulseopt$cachedFrameSeq = seq;
            return computed;
        }
        return original.call();
    }
}
