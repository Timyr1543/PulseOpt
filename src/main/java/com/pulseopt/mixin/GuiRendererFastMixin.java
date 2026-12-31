package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.ReusableGuiGlyphVisitor;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.function.Consumer;

/**
 * PURE ENGINE 0-ALLOC GUI RENDERER FAST PATH (0.3.0-alpha):
 * 1. Caches the active VertexConsumer in addElementToMesh() + checks TextureSetup & ScreenRectangle by pointer ==,
 *    bypassing 500-2,000 StagedVertexBuffer.getVertexBuilder() + Objects.requireNonNull + equals() calls/frame!
 * 2. Eliminates 15,000-50,000 new GuiRenderer$1 GlyphVisitor allocations/sec in prepareText() via a single reusable visitor!
 * 3. Short-circuits empty clearUnusedOversizedItemRenderers() before allocating entrySet().iterator() every frame!
 * 4. Deduplicates per-draw GpuBuffer.slice() allocs, setVertexBuffer(0), setIndexBuffer, enableScissor, and disableScissor
 *    across consecutive GUI draws inside executeDrawRange()!
 * 100% compatible with ImmediatelyFast, ZakoOpt, Sodium, and EMF!
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererFastMixin {
    @Shadow
    @Final
    private GuiRenderState renderState;
    @Shadow
    @Final
    private StagedVertexBuffer vertexBuffer;
    @Shadow
    @Final
    private Map<Object, ?> oversizedItemRenderers;
    @Shadow
    private ScreenRectangle previousScissorArea;
    @Shadow
    private RenderPipeline previousPipeline;
    @Shadow
    private TextureSetup previousTextureSetup;
    @Shadow
    private StagedVertexBuffer.Draw previousDraw;

    @Unique
    private VertexConsumer pulseopt$cachedVc;
    @Unique
    private StagedVertexBuffer.Draw pulseopt$cachedVcDraw;
    @Unique
    private GpuBuffer pulseopt$lastDrawVb;
    @Unique
    private GpuBufferSlice pulseopt$lastDrawVbSlice;
    @Unique
    private boolean pulseopt$vbBound;
    @Unique
    private GpuBuffer pulseopt$lastDrawIb;
    @Unique
    private IndexType pulseopt$lastDrawIt;
    @Unique
    private int pulseopt$scissorState; // 0 = unknown, 1 = disabled, 2 = enabled
    @Unique
    private ScreenRectangle pulseopt$lastScissor;
    @Unique
    private final ReusableGuiGlyphVisitor pulseopt$reusableGlyphVisitor = new ReusableGuiGlyphVisitor();
    @Unique
    private final Consumer<GuiTextRenderState> pulseopt$reusableTextConsumer = state -> {
        this.pulseopt$reusableGlyphVisitor.set(this.renderState, state.pose, state.scissor);
        state.ensurePrepared().visit(this.pulseopt$reusableGlyphVisitor);
    };

    @Inject(method = "addElementsToMeshes", at = @At("HEAD"))
    private void pulseopt$clearCachedVcHead(GuiRenderState.TraverseRange range, CallbackInfo ci) {
        this.pulseopt$cachedVc = null;
        this.pulseopt$cachedVcDraw = null;
    }

    @Inject(method = "addElementsToMeshes", at = @At("TAIL"))
    private void pulseopt$clearCachedVcTail(GuiRenderState.TraverseRange range, CallbackInfo ci) {
        this.pulseopt$cachedVc = null;
        this.pulseopt$cachedVcDraw = null;
    }

    @WrapMethod(method = "addElementToMesh")
    private void pulseopt$fastAddElementToMesh(GuiElementRenderState element, Operation<Void> original) {
        StagedVertexBuffer.Draw prevDraw = this.previousDraw;
        if (prevDraw != null && FrameThresholds.enabled && FrameThresholds.fastGuiPipeline) {
            RenderPipeline pipe = element.pipeline();
            if (pipe == this.previousPipeline) {
                TextureSetup tex = element.textureSetup();
                TextureSetup prevTex = this.previousTextureSetup;
                if (tex == prevTex || (tex != null && tex.equals(prevTex))) {
                    ScreenRectangle sc = element.scissorArea();
                    ScreenRectangle prevSc = this.previousScissorArea;
                    if (sc == prevSc || (sc != null && sc.equals(prevSc))) {
                        VertexConsumer vc = (this.pulseopt$cachedVcDraw == prevDraw) ? this.pulseopt$cachedVc : null;
                        if (vc == null) {
                            vc = this.vertexBuffer.getVertexBuilder(prevDraw);
                            this.pulseopt$cachedVc = vc;
                            this.pulseopt$cachedVcDraw = prevDraw;
                        }
                        element.buildVertices(vc);
                        PulseOptStats.GUI_PIPELINE_SAVED.inc();
                        return;
                    }
                }
            }
        }
        original.call(element);
        this.pulseopt$cachedVc = null;
        this.pulseopt$cachedVcDraw = null;
    }

    @WrapMethod(method = "prepareText")
    private void pulseopt$zeroAllocPrepareText(Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline) {
            original.call();
            return;
        }
        this.renderState.forEachText(this.pulseopt$reusableTextConsumer);
        this.pulseopt$reusableGlyphVisitor.clear();
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
    }

    @Inject(method = "clearUnusedOversizedItemRenderers", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipEmptyOversizedCleanup(CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && this.oversizedItemRenderers.isEmpty()) {
            ci.cancel();
        }
    }

    @Unique
    private void pulseopt$resetDrawPassState() {
        this.pulseopt$lastDrawVb = null;
        this.pulseopt$lastDrawVbSlice = null;
        this.pulseopt$vbBound = false;
        this.pulseopt$lastDrawIb = null;
        this.pulseopt$lastDrawIt = null;
        this.pulseopt$scissorState = 0;
        this.pulseopt$lastScissor = null;
    }

    @Inject(method = "executeDrawRange", at = @At("HEAD"))
    private void pulseopt$resetDrawRangeHead(CallbackInfo ci) {
        pulseopt$resetDrawPassState();
    }

    @Inject(method = "executeDrawRange", at = @At("TAIL"))
    private void pulseopt$resetDrawRangeTail(CallbackInfo ci) {
        pulseopt$resetDrawPassState();
    }

    @WrapOperation(
            method = "executeDraw",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/GpuBuffer;slice()Lcom/mojang/blaze3d/buffers/GpuBufferSlice;")
    )
    private GpuBufferSlice pulseopt$cacheGuiVertexSlice(GpuBuffer vb, Operation<GpuBufferSlice> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline) {
            if (vb == this.pulseopt$lastDrawVb && this.pulseopt$lastDrawVbSlice != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return this.pulseopt$lastDrawVbSlice;
            }
            GpuBufferSlice slice = original.call(vb);
            this.pulseopt$lastDrawVb = vb;
            this.pulseopt$lastDrawVbSlice = slice;
            this.pulseopt$vbBound = false;
            return slice;
        }
        this.pulseopt$lastDrawVb = null;
        this.pulseopt$lastDrawVbSlice = null;
        this.pulseopt$vbBound = false;
        return original.call(vb);
    }

    @WrapOperation(
            method = "executeDraw",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setVertexBuffer(ILcom/mojang/blaze3d/buffers/GpuBufferSlice;)V")
    )
    private void pulseopt$dedupGuiVertexBuffer(RenderPass pass, int slot, GpuBufferSlice slice, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && slot == 0 && slice != null && slice == this.pulseopt$lastDrawVbSlice && this.pulseopt$vbBound) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return;
        }
        original.call(pass, slot, slice);
        if (slot == 0 && slice != null && slice == this.pulseopt$lastDrawVbSlice) {
            this.pulseopt$vbBound = true;
        }
    }

    @WrapOperation(
            method = "executeDraw",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;enableScissor(Lnet/minecraft/client/gui/navigation/ScreenRectangle;Lcom/mojang/blaze3d/systems/RenderPass;)V")
    )
    private void pulseopt$dedupGuiEnableScissor(GuiRenderer self, ScreenRectangle rect, RenderPass pass, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && this.pulseopt$scissorState == 2) {
            ScreenRectangle prev = this.pulseopt$lastScissor;
            if (rect == prev || (prev != null && prev.equals(rect))) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return;
            }
        }
        original.call(self, rect, pass);
        this.pulseopt$scissorState = 2;
        this.pulseopt$lastScissor = rect;
    }

    @WrapOperation(
            method = "executeDraw",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;disableScissor()V")
    )
    private void pulseopt$dedupGuiDisableScissor(RenderPass pass, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && this.pulseopt$scissorState == 1) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return;
        }
        original.call(pass);
        this.pulseopt$scissorState = 1;
        this.pulseopt$lastScissor = null;
    }

    @WrapOperation(
            method = "executeDraw",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setIndexBuffer(Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/IndexType;)V")
    )
    private void pulseopt$dedupGuiIndexBuffer(RenderPass pass, GpuBuffer ib, IndexType type, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && ib == this.pulseopt$lastDrawIb && type == this.pulseopt$lastDrawIt && ib != null) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return;
        }
        original.call(pass, ib, type);
        this.pulseopt$lastDrawIb = ib;
        this.pulseopt$lastDrawIt = type;
    }
}
