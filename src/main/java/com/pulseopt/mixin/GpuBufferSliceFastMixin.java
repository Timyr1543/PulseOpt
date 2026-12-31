package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 BLAZE3D ENGINE OPTIMIZATION (0/65 installed mods!):
 * GpuBufferSlice is an immutable Record, yet GpuBufferSlice.slice(0L, this.length) allocates
 * a brand-new GpuBufferSlice on every full-range sub-slice across uniform, vertex, and index bindings.
 * Returning `this` directly on full-range slices eliminates redundant per-draw GpuBufferSlice allocations.
 */
@Mixin(GpuBufferSlice.class)
public abstract class GpuBufferSliceFastMixin {
    @Shadow
    @Final
    private long length;

    @WrapMethod(method = "slice")
    private GpuBufferSlice pulseopt$reuseFullRangeSlice(
            long subOffset, long subLength, Operation<GpuBufferSlice> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline
                && subOffset == 0L && subLength == this.length) {
            PulseOptStats.GL_CALLS_SAVED.inc();
            return (GpuBufferSlice) (Object) this;
        }
        return original.call(subOffset, subLength);
    }
}
