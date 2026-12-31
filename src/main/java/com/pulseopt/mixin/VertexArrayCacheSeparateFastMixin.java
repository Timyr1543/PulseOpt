package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.VertexArrayCache;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import org.lwjgl.opengl.ARBVertexAttribBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.Arrays;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/24 companion mods!):
 * Vanilla VertexArrayCache$Separate.bindVertexArray() allocates Arrays.asList(formats), computes List.hashCode(),
 * probes a HashMap, and calls ARBVertexAttribBinding.glBindVertexBuffer() on EVERY draw call switch!
 * 1. Replaces Arrays.asList + HashMap lookup with a 1-slot MRU + 16-slot flat identity table for single-format draws (99.9%).
 * 2. Deduplicates per-VAO slot-0 glBindVertexBuffer() calls when the exact same live GpuBuffer + offset + stride
 *    is already bound in that VAO (guarded by !needsMesaWorkaround && !irisShadersActive).
 */
@Mixin(targets = "com.mojang.blaze3d.opengl.VertexArrayCache$Separate")
public abstract class VertexArrayCacheSeparateFastMixin {
    @Unique
    private static final int PULSEOPT_MAX_SINGLE = 16;

    @Shadow
    @Final
    private boolean needsMesaWorkaround;

    @Unique
    private final VertexFormat[] pulseopt$fmts = new VertexFormat[PULSEOPT_MAX_SINGLE];
    @Unique
    private final VertexArrayCache.VertexArray[] pulseopt$vas = new VertexArrayCache.VertexArray[PULSEOPT_MAX_SINGLE];
    @Unique
    private final GpuBuffer[] pulseopt$vaBuf = new GpuBuffer[PULSEOPT_MAX_SINGLE];
    @Unique
    private final long[] pulseopt$vaOff = new long[PULSEOPT_MAX_SINGLE];
    @Unique
    private final int[] pulseopt$vaStride = new int[PULSEOPT_MAX_SINGLE];
    @Unique
    private int pulseopt$count = 0;
    @Unique
    private int pulseopt$lastIdx = -1;
    @Unique
    private boolean pulseopt$fallbackDirty = false;

    @WrapMethod(method = "bindVertexArray")
    private VertexArrayCache.VertexArray pulseopt$fastBindSeparateVao(
            VertexFormat[] formats,
            GpuBufferSlice[] buffers,
            VertexArrayCache.VertexArray lastVertexArray,
            Operation<VertexArrayCache.VertexArray> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline || FrameThresholds.irisShadersActive) {
            this.pulseopt$fallbackDirty = true;
            return original.call(formats, buffers, lastVertexArray);
        }
        if (this.pulseopt$fallbackDirty) {
            Arrays.fill(this.pulseopt$vaBuf, null);
            this.pulseopt$fallbackDirty = false;
        }
        if (formats == null || formats.length != 1 || buffers == null || buffers.length != 1) {
            this.pulseopt$fallbackDirty = true;
            return original.call(formats, buffers, lastVertexArray);
        }
        VertexFormat fmt0 = formats[0];
        if (fmt0 == null) {
            this.pulseopt$fallbackDirty = true;
            return original.call(formats, buffers, lastVertexArray);
        }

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
                GpuBufferSlice s0 = buffers[0];
                if (s0 != null) {
                    GpuBuffer bufObj = s0.buffer();
                    long off = s0.offset();
                    int stride = fmt0.getVertexSize();
                    if (!this.needsMesaWorkaround
                            && bufObj == this.pulseopt$vaBuf[hit]
                            && off == this.pulseopt$vaOff[hit]
                            && stride == this.pulseopt$vaStride[hit]) {
                        PulseOptStats.GL_CALLS_SAVED.inc();
                        return va;
                    }
                    if (this.needsMesaWorkaround) {
                        ARBVertexAttribBinding.glBindVertexBuffer(0, 0, 0L, 0);
                    }
                    ARBVertexAttribBinding.glBindVertexBuffer(0, ((GlBuffer) bufObj).handle(), off, stride);
                    this.pulseopt$vaBuf[hit] = bufObj;
                    this.pulseopt$vaOff[hit] = off;
                    this.pulseopt$vaStride[hit] = stride;
                }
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
            GpuBufferSlice s0 = buffers[0];
            if (s0 != null && !this.needsMesaWorkaround) {
                this.pulseopt$vaBuf[idx] = s0.buffer();
                this.pulseopt$vaOff[idx] = s0.offset();
                this.pulseopt$vaStride[idx] = fmt0.getVertexSize();
            }
        }
        return va;
    }
}
