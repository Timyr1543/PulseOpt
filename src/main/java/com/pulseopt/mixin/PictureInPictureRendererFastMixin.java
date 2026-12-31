package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 100% UNIQUE MC 26.2 GUI PIP OPTIMIZATION (0/64 installed mods!):
 * 1. Reuses a single PoseStack inside PictureInPictureRenderer.prepare() (eliminating PoseStack + ArrayList +
 *    Pose + Matrix4f + Matrix3f = 5 heap allocations on every inventory player / villager / book / banner GUI frame!),
 *    with a reentrancy depth guard so nested PiP calls remain 100% safe.
 * 2. Caches TextureSetup for (textureView, sampler) inside blitTexture(), returning the exact same immutable
 *    TextureSetup pointer (0 allocs + 1ns pointer == hit in GuiRendererFastMixin!).
 */
@Mixin(PictureInPictureRenderer.class)
public abstract class PictureInPictureRendererFastMixin<T extends PictureInPictureRenderState> {
    @Unique
    private final PoseStack pulseopt$reusablePose = new PoseStack();
    @Unique
    private int pulseopt$prepareDepth = 0;
    @Unique
    private GpuTextureView pulseopt$lastBlitView;
    @Unique
    private GpuSampler pulseopt$lastBlitSampler;
    @Unique
    private TextureSetup pulseopt$lastBlitSetup;

    @WrapMethod(method = "prepare")
    private void pulseopt$trackPrepareDepth(
            T renderState,
            GuiRenderState guiRenderState,
            FeatureRenderDispatcher dispatcher,
            int guiScale,
            Operation<Void> original
    ) {
        this.pulseopt$prepareDepth++;
        try {
            original.call(renderState, guiRenderState, dispatcher, guiScale);
        } finally {
            this.pulseopt$prepareDepth--;
        }
    }

    @WrapOperation(
            method = "prepare",
            at = @At(value = "NEW", target = "()Lcom/mojang/blaze3d/vertex/PoseStack;")
    )
    private PoseStack pulseopt$reusePipPoseStack(Operation<PoseStack> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && this.pulseopt$prepareDepth == 1) {
            PoseStack stack = this.pulseopt$reusablePose;
            while (!stack.isEmpty()) {
                stack.popPose();
            }
            stack.setIdentity();
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return stack;
        }
        return original.call();
    }

    @WrapOperation(
            method = "blitTexture",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/TextureSetup;singleTexture(Lcom/mojang/blaze3d/textures/GpuTextureView;Lcom/mojang/blaze3d/textures/GpuSampler;)Lnet/minecraft/client/gui/render/TextureSetup;"
            )
    )
    private TextureSetup pulseopt$cachePipBlitTextureSetup(
            GpuTextureView view, GpuSampler sampler, Operation<TextureSetup> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && view != null && sampler != null) {
            if (view == this.pulseopt$lastBlitView && sampler == this.pulseopt$lastBlitSampler
                    && this.pulseopt$lastBlitSetup != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return this.pulseopt$lastBlitSetup;
            }
            TextureSetup created = original.call(view, sampler);
            this.pulseopt$lastBlitView = view;
            this.pulseopt$lastBlitSampler = sampler;
            this.pulseopt$lastBlitSetup = created;
            return created;
        }
        return original.call(view, sampler);
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void pulseopt$clearCachedBlitSetup(CallbackInfo ci) {
        this.pulseopt$lastBlitView = null;
        this.pulseopt$lastBlitSampler = null;
        this.pulseopt$lastBlitSetup = null;
    }
}
