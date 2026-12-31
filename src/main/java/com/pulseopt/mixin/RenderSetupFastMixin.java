package com.pulseopt.mixin;

import com.mojang.blaze3d.systems.SamplerCache;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/65 opt mods; 100% Polytone-compatible!):
 * Vanilla RenderSetup.prepareTextures() allocates ImmutableList.Builder + Object[] + 1-3 PreparedRenderType$Texture
 * records + HashMap$EntryIterator + TextureManager.getTexture() HashMap lookups on EVERY RenderType.prepare() call!
 *
 * Injects right before ImmutableList.builderWithExpectedSize() — AFTER Polytone's @ModifyVariable on lightmapView —
 * and caches the immutable texture list for the current frame keyed by (overlayView, lightmapView, textureManager, samplerCache).
 * Zero allocations on repeat RenderType.prepare() within the same frame, AND identical list reference (==) speeds up
 * RenderTypeFeatureRendererExecuteMixin texture-run deduplication!
 */
@Mixin(RenderSetup.class)
public abstract class RenderSetupFastMixin {
    @Unique
    private List<PreparedRenderType.Texture> pulseopt$cachedTextures;
    @Unique
    private int pulseopt$cachedFrameSeq = -1;
    @Unique
    private GpuTextureView pulseopt$cachedOverlay;
    @Unique
    private GpuTextureView pulseopt$cachedLightmap;
    @Unique
    private TextureManager pulseopt$cachedTm;
    @Unique
    private SamplerCache pulseopt$cachedSc;

    @Inject(
            method = "prepareTextures",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/google/common/collect/ImmutableList;builderWithExpectedSize(I)Lcom/google/common/collect/ImmutableList$Builder;"
            ),
            cancellable = true
    )
    private void pulseopt$reuseFrameTextures(
            TextureManager textureManager,
            SamplerCache samplerCache,
            GpuTextureView overlayView,
            GpuTextureView lightmapView,
            CallbackInfoReturnable<List<PreparedRenderType.Texture>> cir
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline
                || FrameThresholds.irisShadersActive || !AdaptiveFpsGovernor.isRenderThread()) {
            return;
        }
        List<PreparedRenderType.Texture> cached = this.pulseopt$cachedTextures;
        if (cached != null
                && this.pulseopt$cachedFrameSeq == FrameThresholds.frameSeq
                && this.pulseopt$cachedOverlay == overlayView
                && this.pulseopt$cachedLightmap == lightmapView
                && this.pulseopt$cachedTm == textureManager
                && this.pulseopt$cachedSc == samplerCache) {
            PulseOptStats.RENDER_TYPE_PREP_SAVED.inc();
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "prepareTextures", at = @At("RETURN"))
    private void pulseopt$storeFrameTextures(
            TextureManager textureManager,
            SamplerCache samplerCache,
            GpuTextureView overlayView,
            GpuTextureView lightmapView,
            CallbackInfoReturnable<List<PreparedRenderType.Texture>> cir
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline
                || FrameThresholds.irisShadersActive || !AdaptiveFpsGovernor.isRenderThread()) {
            return;
        }
        List<PreparedRenderType.Texture> result = cir.getReturnValue();
        if (result != null && !result.isEmpty()) {
            this.pulseopt$cachedTextures = result;
            this.pulseopt$cachedFrameSeq = FrameThresholds.frameSeq;
            this.pulseopt$cachedOverlay = overlayView;
            this.pulseopt$cachedLightmap = lightmapView;
            this.pulseopt$cachedTm = textureManager;
            this.pulseopt$cachedSc = samplerCache;
        }
    }
}
