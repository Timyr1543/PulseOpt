package com.pulseopt.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.GlSamplerPairAccess;
import com.pulseopt.stats.PulseOptStats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;

/**
 * PURE ENGINE 0-ALLOC GL RENDER-PASS STATE DEDUPLICATOR (0.3.0-alpha):
 * 1. Short-circuits identical setPipeline() calls before GlDevice.getOrCompilePipeline() HashMap lookup!
 * 2. Short-circuits identical bindTexture() calls — eliminating new TextureViewAndSampler allocs, HashMap.put,
 *    and dirtyUniforms re-uploads for unchanged Sampler0/Sampler1 (overlay)/Sampler2 (lightmap)!
 * 3. Short-circuits identical setUniform(GpuBufferSlice|GpuBuffer) calls — eliminating GpuBuffer.slice() allocs
 *    and redundant glBindBufferRange() calls!
 * 100% mathematically equivalent to vanilla (pipeline switches still mark all bound uniforms/samplers dirty!).
 */
@Mixin(targets = "com.mojang.blaze3d.opengl.GlRenderPass")
public abstract class GlRenderPassFastMixin {
    @Shadow
    protected GlRenderPipeline pipeline;

    @Shadow
    @Final
    protected HashMap<String, GpuBufferSlice> uniforms;

    @Shadow
    @Final
    protected HashMap<String, Object> samplers;

    @Inject(method = "setPipeline", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipSamePipeline(RenderPipeline nextPipeline, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && !FrameThresholds.irisShadersActive
                && this.pipeline != null && this.pipeline.info() == nextPipeline) {
            PulseOptStats.GL_CALLS_SAVED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "bindTexture", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipSameTextureBind(String name, GpuTextureView view, GpuSampler sampler, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && !FrameThresholds.irisShadersActive && sampler != null && name != null) {
            Object existing = this.samplers.get(name);
            if (existing instanceof GlSamplerPairAccess pair
                    && pair.pulseopt$view() == view
                    && pair.pulseopt$sampler() == sampler) {
                PulseOptStats.GL_CALLS_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "setUniform(Ljava/lang/String;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipSameUniformSlice(String name, GpuBufferSlice slice, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && !FrameThresholds.irisShadersActive && slice != null && name != null) {
            GpuBufferSlice cur = this.uniforms.get(name);
            if (cur != null && (cur == slice
                    || (cur.buffer() == slice.buffer() && cur.offset() == slice.offset() && cur.length() == slice.length()))) {
                PulseOptStats.GL_CALLS_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "setUniform(Ljava/lang/String;Lcom/mojang/blaze3d/buffers/GpuBuffer;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipSameUniformBuffer(String name, GpuBuffer buffer, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && !FrameThresholds.irisShadersActive && buffer != null && name != null) {
            GpuBufferSlice cur = this.uniforms.get(name);
            if (cur != null && cur.buffer() == buffer && cur.offset() == 0L && cur.length() == buffer.size()) {
                PulseOptStats.GL_CALLS_SAVED.inc();
                ci.cancel();
            }
        }
    }
}
