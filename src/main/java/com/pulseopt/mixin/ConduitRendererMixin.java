package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ConduitRenderer;
import net.minecraft.client.renderer.blockentity.state.ConduitRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE LOD (0.3.0-alpha, 0-Volatile):
 * Skips rendering expensive multi-pass rotating conduit shell/wind/eye models beyond conduitMaxDistance.
 */
@Mixin(ConduitRenderer.class)
public abstract class ConduitRendererMixin {

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ConduitRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$cullDistantConduit(
            ConduitRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantBellConduits
                || renderState == null || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        BlockPos pos = renderState.blockPos;
        if (pos == null) {
            return;
        }
        double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
        double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
        double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
        if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.conduitDistSq) {
            PulseOptStats.MICRO_BE_LOD_SAVED.inc();
            ci.cancel();
        }
    }
}
