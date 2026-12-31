package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional GPU Fill-Rate Optimizer (0.2.0-alpha):
 * Skips the fullscreen alpha-blended vignette overlay pass (saving 2-4M blended pixels/frame on GPU!)
 * when skipVignette is enabled (OFF in ENGINE/BALANCED, ON in ULTRA/HYPER, toggleable in F9).
 */
@Mixin(Hud.class)
public abstract class HudVignetteMixin {

    @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipVignettePass(GuiGraphicsExtractor graphics, Entity entity, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.skipVignette) {
            PulseOptStats.SKY_CLOUD_WEATHER_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "updateVignetteBrightness", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipVignetteLightScan(Entity entity, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.skipVignette) {
            ci.cancel();
        }
    }
}
