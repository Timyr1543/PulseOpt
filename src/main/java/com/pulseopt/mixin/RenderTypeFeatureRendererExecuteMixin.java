package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.RenderTypeGroupAccess;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;

/**
 * PURE ENGINE COALESCED RENDER-PASS BATCHING (0.3.0-alpha+):
 * Coalesces all consecutive draws sharing the same (colorView, depthView) into ONE single RenderPass,
 * binding default uniforms, vertex buffer, index buffer, pipeline, scissor rect, textures (local 0-HashMap dedup!),
 * and DynamicTransforms ONLY when they actually change!
 * Automatically defers to vanilla whenever an Iris shader pack is active (100% active when Iris has shaders OFF!).
 */
@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererExecuteMixin {
    @Unique
    private static final Supplier<String> PULSEOPT_BATCH_PASS_LABEL = () -> "PulseOpt coalesced feature pass";

    @Shadow
    @Final
    private List<?> groups;

    @WrapMethod(method = "executeGroup")
    private void pulseopt$coalescedExecuteGroup(
            FeatureFrameContext ctx,
            int groupIndex,
            List<?> submits,
            boolean translucent,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline || FrameThresholds.irisShadersActive) {
            original.call(ctx, groupIndex, submits, translucent);
            return;
        }
        Object rawGroup = this.groups.get(groupIndex);
        if (!(rawGroup instanceof RenderTypeGroupAccess group)) {
            original.call(ctx, groupIndex, submits, translucent);
            return;
        }
        List<StagedVertexBuffer.Draw> draws = group.pulseopt$draws();
        int count = draws.size();
        if (count <= 1) {
            original.call(ctx, groupIndex, submits, translucent);
            return;
        }

        List<PreparedRenderType> renderTypes = group.pulseopt$drawRenderTypes();
        StagedVertexBuffer staged = ctx.stagedVertexBuffer();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuTextureView colorOverride = RenderSystem.outputColorTextureOverride;
        GpuTextureView depthOverride = RenderSystem.outputDepthTextureOverride;

        RenderPass openPass = null;
        GpuTextureView openColor = null;
        GpuTextureView openDepth = null;
        RenderPipeline lastPipeline = null;
        GpuBufferSlice lastDyn = null;
        GpuBuffer lastVb = null;
        GpuBuffer lastIb = null;
        IndexType lastIt = null;
        boolean scissorActive = false;
        int lastScX = 0, lastScY = 0, lastScW = 0, lastScH = 0;

        // Local 0-HashMap texture-run dedup (Sampler0, Sampler1 overlay, Sampler2 lightmap)
        List<PreparedRenderType.Texture> lastTextures = null;
        GpuTextureView lastS0View = null, lastS1View = null, lastS2View = null;
        GpuSampler lastS0Samp = null, lastS1Samp = null, lastS2Samp = null;

        try {
            for (int i = 0; i < count; i++) {
                StagedVertexBuffer.ExecuteInfo info = staged.getExecuteInfo(draws.get(i));
                if (info == null) {
                    continue;
                }
                PreparedRenderType prepared = renderTypes.get(i);
                RenderTarget rt = prepared.outputTarget().getRenderTarget();
                GpuTextureView colorView = (colorOverride != null) ? colorOverride : rt.getColorTextureView();
                GpuTextureView depthView = rt.useDepth
                        ? ((depthOverride != null) ? depthOverride : rt.getDepthTextureView())
                        : null;

                if (openPass == null || colorView != openColor || depthView != openDepth) {
                    if (openPass != null) {
                        openPass.close();
                    }
                    openPass = encoder.createRenderPass(
                            PULSEOPT_BATCH_PASS_LABEL,
                            colorView,
                            Optional.empty(),
                            depthView,
                            OptionalDouble.empty()
                    );
                    RenderSystem.bindDefaultUniforms(openPass);
                    openColor = colorView;
                    openDepth = depthView;
                    lastPipeline = null;
                    lastDyn = null;
                    lastVb = null;
                    lastIb = null;
                    lastIt = null;
                    scissorActive = false;
                    lastTextures = null;
                    lastS0View = null; lastS1View = null; lastS2View = null;
                    lastS0Samp = null; lastS1Samp = null; lastS2Samp = null;
                } else {
                    PulseOptStats.RENDER_PASSES_MERGED.inc();
                }

                RenderPipeline pipeline = prepared.pipeline();
                if (pipeline != lastPipeline) {
                    openPass.setPipeline(pipeline);
                    lastPipeline = pipeline;
                }

                ScissorState sc = prepared.scissorState();
                if (sc.enabled()) {
                    int sx = sc.x(), sy = sc.y(), sw = sc.width(), sh = sc.height();
                    if (!scissorActive || sx != lastScX || sy != lastScY || sw != lastScW || sh != lastScH) {
                        openPass.enableScissor(sx, sy, sw, sh);
                        scissorActive = true;
                        lastScX = sx; lastScY = sy; lastScW = sw; lastScH = sh;
                    }
                } else if (scissorActive) {
                    openPass.disableScissor();
                    scissorActive = false;
                }

                GpuBufferSlice dyn = prepared.dynamicTransforms();
                if (dyn != lastDyn) {
                    openPass.setUniform("DynamicTransforms", dyn);
                    lastDyn = dyn;
                }

                GpuBuffer vb = info.vertexBuffer();
                if (vb != lastVb) {
                    openPass.setVertexBuffer(0, vb.slice());
                    lastVb = vb;
                }

                List<PreparedRenderType.Texture> textures = prepared.textures();
                if (textures != lastTextures) {
                    lastTextures = textures;
                    for (int t = 0, tn = textures.size(); t < tn; t++) {
                        PreparedRenderType.Texture tex = textures.get(t);
                        String tName = tex.name();
                        GpuTextureView tView = tex.textureView();
                        GpuSampler tSamp = tex.sampler();
                        if ("Sampler0".equals(tName)) {
                            if (tView == lastS0View && tSamp == lastS0Samp) {
                                PulseOptStats.GL_CALLS_SAVED.inc();
                                continue;
                            }
                            lastS0View = tView;
                            lastS0Samp = tSamp;
                        } else if ("Sampler1".equals(tName)) {
                            if (tView == lastS1View && tSamp == lastS1Samp) {
                                PulseOptStats.GL_CALLS_SAVED.inc();
                                continue;
                            }
                            lastS1View = tView;
                            lastS1Samp = tSamp;
                        } else if ("Sampler2".equals(tName)) {
                            if (tView == lastS2View && tSamp == lastS2Samp) {
                                PulseOptStats.GL_CALLS_SAVED.inc();
                                continue;
                            }
                            lastS2View = tView;
                            lastS2Samp = tSamp;
                        }
                        openPass.bindTexture(tName, tView, tSamp);
                    }
                } else {
                    PulseOptStats.GL_CALLS_SAVED.inc();
                }

                GpuBuffer ib = info.indexBuffer();
                IndexType it = info.indexType();
                if (ib != lastIb || it != lastIt) {
                    openPass.setIndexBuffer(ib, it);
                    lastIb = ib;
                    lastIt = it;
                }

                openPass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
            }
        } finally {
            if (openPass != null) {
                openPass.close();
            }
        }
    }
}
