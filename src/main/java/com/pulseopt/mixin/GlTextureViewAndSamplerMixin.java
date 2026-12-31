package com.pulseopt.mixin;

import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.pulseopt.client.GlSamplerPairAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Zero-reflection accessor mixin on package-private GlRenderPass$TextureViewAndSampler
 * so GlRenderPassFastMixin can deduplicate redundant bindTexture calls in O(1).
 */
@Mixin(targets = "com.mojang.blaze3d.opengl.GlRenderPass$TextureViewAndSampler")
public abstract class GlTextureViewAndSamplerMixin implements GlSamplerPairAccess {
    @Shadow
    public abstract GlTextureView view();

    @Shadow
    public abstract GlSampler sampler();

    @Override
    public GpuTextureView pulseopt$view() {
        return this.view();
    }

    @Override
    public GpuSampler pulseopt$sampler() {
        return this.sampler();
    }
}
