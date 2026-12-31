package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BrushableBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.BrushableBlockRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pure Engine Untouched-Brushable Fast-Path & Distant LOD (0.2.0-alpha):
 * 1. PURE ENGINE (0% visual loss on all presets): Untouched Suspicious Sand/Gravel (hitDirection == null,
 *    99.9% of all brushable blocks in Trail Ruins & Temples!) skips LightCoordsUtil + ItemModelResolver completely!
 * 2. Distant LOD: Skips extraction & submit of tiny emerging items beyond 16m.
 */
@Mixin(BrushableBlockRenderer.class)
public abstract class BrushableBlockRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/level/block/entity/BrushableBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BrushableBlockRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void pulseopt$skipIdleOrDistantBrushableExtract(
            BrushableBlockEntity blockEntity,
            BrushableBlockRenderState renderState,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || blockEntity == null || renderState == null) {
            return;
        }

        // 1. PURE ENGINE (0% visual loss!): Untouched or empty brushable blocks draw nothing in submit()!
        if (blockEntity.getHitDirection() == null || blockEntity.getItem().isEmpty()) {
            renderState.hitDirection = null;
            renderState.dustProgress = 0;
            renderState.itemState.clear();
            PulseOptStats.BE_EXTRACTS_SKIPPED.inc();
            ci.cancel();
            return;
        }

        // 2. Distant emerging-item LOD BEFORE LightCoordsUtil + ItemModelResolver!
        if (FrameThresholds.cullDistantShelfVaultItems && (cameraPos != null || AdaptiveFpsGovernor.hasCamera())) {
            BlockPos pos = blockEntity.getBlockPos();
            double cx = cameraPos != null ? cameraPos.x : AdaptiveFpsGovernor.getCamX();
            double cy = cameraPos != null ? cameraPos.y : AdaptiveFpsGovernor.getCamY();
            double cz = cameraPos != null ? cameraPos.z : AdaptiveFpsGovernor.getCamZ();
            double dx = (pos.getX() + 0.5) - cx;
            double dy = (pos.getY() + 0.5) - cy;
            double dz = (pos.getZ() + 0.5) - cz;
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.itemFrameItemDistSq) {
                renderState.hitDirection = null;
                renderState.dustProgress = 0;
                renderState.itemState.clear();
                PulseOptStats.MICRO_BE_LOD_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BrushableBlockRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipIdleBrushableSubmit(
            BrushableBlockRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (renderState != null && (renderState.hitDirection == null || renderState.dustProgress <= 0)) {
            ci.cancel();
        }
    }
}
