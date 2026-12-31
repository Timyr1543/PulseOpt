package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "extract", at = @At("HEAD"))
    private void pulseopt$onFrameExtractStart(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (renderLevel) {
            AdaptiveFpsGovernor.onFrameStart();
        } else {
            AdaptiveFpsGovernor.onMenuFrameTick();
        }
    }
}
