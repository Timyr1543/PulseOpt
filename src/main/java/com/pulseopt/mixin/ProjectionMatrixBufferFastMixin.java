package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/24 companion mods!):
 * ProjectionMatrixBuffer.getBuffer(Matrix4f) unconditionally pushes LWJGL MemoryStack, writes Std140Builder,
 * allocates GpuBuffer.slice(), and invokes glBufferSubData even when the Matrix4f is bit-for-bit identical!
 * Caching the last uploaded direct Matrix4f eliminates redundant GPU buffer uploads and pipeline syncs.
 */
@Mixin(ProjectionMatrixBuffer.class)
public abstract class ProjectionMatrixBufferFastMixin {
    @Shadow
    @Final
    private GpuBufferSlice bufferSlice;

    @Unique
    private final Matrix4f pulseopt$lastDirectMat = new Matrix4f();
    @Unique
    private boolean pulseopt$hasDirectMat = false;

    @Inject(
            method = "getBuffer(Lnet/minecraft/client/renderer/Projection;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;",
            at = @At("HEAD")
    )
    private void pulseopt$invalidateDirectOnProjection(Projection proj, CallbackInfoReturnable<GpuBufferSlice> cir) {
        this.pulseopt$hasDirectMat = false;
    }

    @WrapMethod(method = "getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;")
    private GpuBufferSlice pulseopt$dedupDirectMatrixUpload(Matrix4f matrix, Operation<GpuBufferSlice> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && !FrameThresholds.irisShadersActive && matrix != null) {
            if (this.pulseopt$hasDirectMat && this.pulseopt$lastDirectMat.equals(matrix)) {
                PulseOptStats.GL_CALLS_SAVED.inc();
                return this.bufferSlice;
            }
            GpuBufferSlice result = original.call(matrix);
            this.pulseopt$lastDirectMat.set(matrix);
            this.pulseopt$hasDirectMat = true;
            return result;
        }
        this.pulseopt$hasDirectMat = false;
        return original.call(matrix);
    }
}
