package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.client.renderer.blockentity.state.EnchantTableRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnchantTableRenderer.class)
public abstract class EnchantTableRendererMixin {

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/EnchantTableRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$cullDistantEnchantBook(
            EnchantTableRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullEnchantBooks || renderState == null) {
            return;
        }
        if (FrameThresholds.enchantBookCullAll) {
            PulseOptStats.BEACON_ENCHANT_CULLED.inc();
            ci.cancel();
            return;
        }
        BlockPos pos = renderState.blockPos;
        if (pos != null && AdaptiveFpsGovernor.hasCamera()) {
            double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
            double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
            double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.enchantBookDistSq) {
                PulseOptStats.BEACON_ENCHANT_CULLED.inc();
                ci.cancel();
            }
        }
    }
}
