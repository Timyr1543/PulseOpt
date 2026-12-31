package com.pulseopt.client;

import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;

/**
 * Zero-reflection accessor bridge implemented by GlTextureViewAndSamplerMixin
 * for package-private GlRenderPass$TextureViewAndSampler.
 */
public interface GlSamplerPairAccess {
    GpuTextureView pulseopt$view();

    GpuSampler pulseopt$sampler();
}
