package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE LOD / 0-VOLATILE (0.3.0-alpha):
 * Skips text splitting / layout AFTER super.extractRenderState() (ensuring entityType & coordinates
 * are ALWAYS populated so EntityRenderDispatcher.getRenderer() can never NPE!) AND skips submitInner
 * for unreadable distant floating TextDisplay holograms!
 */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public abstract class TextDisplayRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/DisplayRenderer;extractRenderState(Lnet/minecraft/world/entity/Display;Lnet/minecraft/client/renderer/entity/state/DisplayEntityRenderState;F)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void pulseopt$skipDistantTextDisplayExtract(
            Display.TextDisplay entity,
            TextDisplayEntityRenderState renderState,
            float partialTick,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.cullDistantTextDisplays
                && renderState != null && renderState.distanceToCameraSq > FrameThresholds.textDisplayDistSq) {
            renderState.textRenderState = null;
            renderState.cachedInfo = null;
            PulseOptStats.TEXT_DISPLAY_CULLED.inc();
            ci.cancel();
        }
    }

    @WrapMethod(method = "submitInner(Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V")
    private void pulseopt$cullDistantTextDisplays(
            TextDisplayEntityRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            float partialTick,
            Operation<Void> original
    ) {
        if (renderState != null && renderState.textRenderState == null) {
            return;
        }
        if (FrameThresholds.enabled && FrameThresholds.cullDistantTextDisplays
                && renderState != null && renderState.distanceToCameraSq > FrameThresholds.textDisplayDistSq) {
            PulseOptStats.TEXT_DISPLAY_CULLED.inc();
            return;
        }
        original.call(renderState, poseStack, collector, lightCoords, partialTick);
    }
}
