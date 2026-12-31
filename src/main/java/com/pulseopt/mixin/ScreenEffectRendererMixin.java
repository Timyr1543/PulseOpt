package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * Skips allocating a ~200-byte PoseStack inside ScreenEffectRenderer.submit() whenever the player
 * is in third-person or sleeping and no Totem item-activation animation is playing!
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @Shadow
    private int itemActivationTicks;

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void pulseopt$fastExitIdleScreenEffect(
            boolean isFirstPerson,
            boolean isSleeping,
            float partialTick,
            SubmitNodeCollector collector,
            boolean isHudHidden,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && (!isFirstPerson || isSleeping)
                && (isHudHidden || this.itemActivationTicks <= 0)) {
            PulseOptStats.GPU_PASSES_SKIPPED.inc();
            ci.cancel();
        }
    }
}
