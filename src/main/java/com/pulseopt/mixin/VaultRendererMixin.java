package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.VaultRenderer;
import net.minecraft.client.renderer.blockentity.state.VaultRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pre-Extraction Trial Vault LOD (0.2.0-alpha):
 * Skips ItemClusterRenderState allocation + ItemModelResolver.updateForTopItem() BEFORE extraction
 * for distant Trial Vaults (the vault block itself stays 100% visible in the chunk mesh).
 */
@Mixin(VaultRenderer.class)
public abstract class VaultRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/level/block/entity/vault/VaultBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/VaultRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void pulseopt$skipDistantVaultExtract(
            VaultBlockEntity blockEntity,
            VaultRenderState renderState,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantShelfVaultItems
                || blockEntity == null || renderState == null) {
            return;
        }
        if (cameraPos != null || AdaptiveFpsGovernor.hasCamera()) {
            BlockPos pos = blockEntity.getBlockPos();
            double cx = cameraPos != null ? cameraPos.x : AdaptiveFpsGovernor.getCamX();
            double cy = cameraPos != null ? cameraPos.y : AdaptiveFpsGovernor.getCamY();
            double cz = cameraPos != null ? cameraPos.z : AdaptiveFpsGovernor.getCamZ();
            double dx = (pos.getX() + 0.5) - cx;
            double dy = (pos.getY() + 0.5) - cy;
            double dz = (pos.getZ() + 0.5) - cz;
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.itemFrameItemDistSq) {
                renderState.displayItem = null;
                PulseOptStats.MICRO_BE_LOD_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/VaultRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipEmptyVaultSubmit(
            VaultRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (renderState != null && renderState.displayItem == null) {
            ci.cancel();
        }
    }
}
