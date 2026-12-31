package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.VertexArrayCache;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/24 companion mods!):
 * Eliminates per-draw Arrays.asList(formats) allocations & HashMap lookups in VertexArrayCache$Emulated
 * (used on OpenGL drivers without ARB_vertex_attrib_binding) via a flat 16-slot MRU identity cache.
 */
@Mixin(targets = "com.mojang.blaze3d.opengl.VertexArrayCache$Emulated")
public abstract class VertexArrayCacheEmulatedFastMixin {
    @Unique
    private static final int PULSEOPT_MAX_SINGLE = 16;

    @Shadow
    private static void setupCombinedAttributes(VertexFormat[] formats, boolean enable, GpuBufferSlice[] buffers) {
    }

    @Unique
    private final VertexFormat[] pulseopt$fmts = new VertexFormat[PULSEOPT_MAX_SINGLE];
    @Unique
    private final VertexArrayCache.VertexArray[] pulseopt$vas = new VertexArrayCache.VertexArray[PULSEOPT_MAX_SINGLE];
    @Unique
    private int pulseopt$count = 0;
    @Unique
    private int pulseopt$lastIdx = -1;

    @WrapMethod(method = "bindVertexArray")
    private VertexArrayCache.VertexArray pulseopt$fastBindEmulatedVao(
            VertexFormat[] formats,
            GpuBufferSlice[] buffers,
            VertexArrayCache.VertexArray lastVertexArray,
            Operation<VertexArrayCache.VertexArray> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline || FrameThresholds.irisShadersActive
                || formats == null || formats.length != 1 || formats[0] == null) {
            return original.call(formats, buffers, lastVertexArray);
        }
        VertexFormat fmt0 = formats[0];
        int hit = -1;
        int last = this.pulseopt$lastIdx;
        if (last >= 0 && this.pulseopt$fmts[last] == fmt0) {
            hit = last;
        } else {
            int n = this.pulseopt$count;
            VertexFormat[] fmts = this.pulseopt$fmts;
            for (int i = 0; i < n; i++) {
                if (fmts[i] == fmt0) {
                    hit = i;
                    this.pulseopt$lastIdx = i;
                    break;
                }
            }
        }

        if (hit >= 0) {
            VertexArrayCache.VertexArray va = this.pulseopt$vas[hit];
            GlStateManager._glBindVertexArray(((VertexArrayAccessor) va).pulseopt$getId());
            if (va != lastVertexArray) {
                setupCombinedAttributes(formats, false, buffers);
            }
            PulseOptStats.GL_CALLS_SAVED.inc();
            return va;
        }

        VertexArrayCache.VertexArray va = original.call(formats, buffers, lastVertexArray);
        if (va != null && this.pulseopt$count < PULSEOPT_MAX_SINGLE) {
            int idx = this.pulseopt$count++;
            this.pulseopt$fmts[idx] = fmt0;
            this.pulseopt$vas[idx] = va;
            this.pulseopt$lastIdx = idx;
        }
        return va;
    }
}
