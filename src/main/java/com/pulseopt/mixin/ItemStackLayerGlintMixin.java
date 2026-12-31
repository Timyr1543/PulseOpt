package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class ItemStackLayerGlintMixin {

    @Inject(method = "setFoilType", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipEnchantmentGlint(ItemStackRenderState.FoilType foilType, CallbackInfo ci) {
        if (FrameThresholds.enabled && FrameThresholds.disableEnchantmentGlint
                && foilType != ItemStackRenderState.FoilType.NONE) {
            PulseOptStats.GLINTS_CULLED.inc();
            ci.cancel();
        }
    }
}
