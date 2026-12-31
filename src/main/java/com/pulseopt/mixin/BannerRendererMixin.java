package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.state.BannerRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Strips extra dye pattern overlay layers from distant banners so they render in 1 draw call instead of up to 7!
 */
@Mixin(BannerRenderer.class)
public abstract class BannerRendererMixin {

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BannerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD")
    )
    private void pulseopt$simplifyDistantBannerPatterns(
            BannerRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantBannerPatterns || renderState == null
                || renderState.patterns == null || renderState.patterns.layers().isEmpty()
                || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        BlockPos pos = renderState.blockPos;
        if (pos == null) {
            return;
        }
        double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
        double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
        double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
        if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.bannerPatternDistSq) {
            renderState.patterns = BannerPatternLayers.EMPTY;
            PulseOptStats.BANNER_CAMPFIRE_SAVED.inc();
        }
    }
}
