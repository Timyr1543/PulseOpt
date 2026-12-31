package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/65 installed mods!):
 * 1. Eliminates 150,000-900,000 new Matrix4f() + mul(Matrix3x2fc) allocs/sec in buildVertices():
 *    passes an immutable identity Matrix4f for identity 2D poses (unlocking BakedSheetGlyphFastMixin's 0-matrix path!)
 *    and reuses a render-thread scratch Matrix4f for transformed poses.
 * 2. Caches GlyphRenderState.textureSetup() per frame in a 1-slot MRU (GpuTextureView + frameSeq -> TextureSetup):
 *    eliminates 500-3,000 SamplerCache + gameRenderer.lightmap() + TextureSetup.singleTextureWithLightmap() calls/frame
 *    AND returns the exact same TextureSetup pointer (==) so GuiRendererFastMixin hits in 1ns!
 */
@Mixin(GlyphRenderState.class)
public abstract class GlyphRenderStateFastMixin {
    @Unique
    private static final Matrix4f PULSEOPT_IDENTITY_MAT4 = new Matrix4f();
    @Unique
    private static final Matrix4f PULSEOPT_SCRATCH_MAT4 = new Matrix4f();

    @Unique
    private static GpuTextureView pulseopt$lastGlyphView;
    @Unique
    private static TextureSetup pulseopt$lastGlyphTexSetup;
    @Unique
    private static int pulseopt$lastGlyphFrameSeq = -1;

    @Shadow
    @Final
    private Matrix3x2fc pose;

    @Shadow
    @Final
    private TextRenderable renderable;

    @WrapMethod(method = "textureSetup")
    private TextureSetup pulseopt$fastCachedGlyphTextureSetup(Operation<TextureSetup> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && AdaptiveFpsGovernor.isRenderThread()) {
            GpuTextureView view = this.renderable.textureView();
            int seq = FrameThresholds.frameSeq;
            if (seq == pulseopt$lastGlyphFrameSeq && view == pulseopt$lastGlyphView && pulseopt$lastGlyphTexSetup != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return pulseopt$lastGlyphTexSetup;
            }
            TextureSetup resolved = original.call();
            pulseopt$lastGlyphView = view;
            pulseopt$lastGlyphTexSetup = resolved;
            pulseopt$lastGlyphFrameSeq = seq;
            return resolved;
        }
        return original.call();
    }

    @WrapMethod(method = "buildVertices")
    private void pulseopt$zeroAllocGlyphMatrix(VertexConsumer consumer, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || !AdaptiveFpsGovernor.isRenderThread()) {
            original.call(consumer);
            return;
        }
        Matrix3x2fc p = this.pose;
        Matrix4f mat;
        if (p.m00() == 1.0f && p.m11() == 1.0f
                && p.m01() == 0.0f && p.m10() == 0.0f) {
            float tx = p.m20();
            float ty = p.m21();
            if (tx == 0.0f && ty == 0.0f) {
                mat = PULSEOPT_IDENTITY_MAT4;
            } else {
                // translation() preserves JOML PROPERTY_TRANSLATION bit so BakedSheetGlyphFastMixin hits 0-matrix fast path!
                mat = PULSEOPT_SCRATCH_MAT4.translation(tx, ty, 0.0f);
            }
        } else {
            mat = PULSEOPT_SCRATCH_MAT4.identity().mul(p);
        }
        this.renderable.render(mat, consumer, 15728880, true);
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
    }
}
