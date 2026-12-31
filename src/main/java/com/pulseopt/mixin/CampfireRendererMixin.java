package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.client.renderer.blockentity.state.CampfireRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Zero-Alloc Campfire Pre-Extraction & Distant Food LOD (0.2.0-alpha):
 * 1. PURE ENGINE (0% visual loss on all presets): Vanilla allocates new ArrayList + 4x new ItemStackRenderState
 *    + calls ItemModelResolver.updateForTopItem 4x EVERY FRAME even on completely EMPTY campfires!
 *    Short-circuiting empty campfires eliminates 100% of that GC churn even 1 block away!
 * 2. Distant LOD: Also skips extraction & submit of the 4 tiny cooking food items beyond campfireItemMaxDistance.
 */
@Mixin(CampfireRenderer.class)
public abstract class CampfireRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/CampfireRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void pulseopt$skipEmptyOrDistantCampfireExtract(
            CampfireBlockEntity blockEntity,
            CampfireRenderState renderState,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || blockEntity == null || renderState == null) {
            return;
        }

        // 1. PURE ENGINE (0% visual loss!): Skip all 5 allocations + 4 model lookups when campfire has 0 cooking items!
        NonNullList<ItemStack> items = blockEntity.getItems();
        boolean hasAnyItem = false;
        for (int i = 0, len = items.size(); i < len; i++) {
            if (!items.get(i).isEmpty()) {
                hasAnyItem = true;
                break;
            }
        }
        if (!hasAnyItem) {
            renderState.facing = blockEntity.getBlockState().getValue(CampfireBlock.FACING);
            renderState.items = List.of();
            PulseOptStats.BE_EXTRACTS_SKIPPED.inc();
            ci.cancel();
            return;
        }

        // 2. Distant cooking-item LOD BEFORE allocating 4x ItemStackRenderState + resolving models!
        if (FrameThresholds.cullDistantCampfireItems) {
            BlockPos pos = blockEntity.getBlockPos();
            double cx = cameraPos != null ? cameraPos.x : AdaptiveFpsGovernor.getCamX();
            double cy = cameraPos != null ? cameraPos.y : AdaptiveFpsGovernor.getCamY();
            double cz = cameraPos != null ? cameraPos.z : AdaptiveFpsGovernor.getCamZ();
            if (cameraPos != null || AdaptiveFpsGovernor.hasCamera()) {
                double dx = (pos.getX() + 0.5) - cx;
                double dy = (pos.getY() + 0.5) - cy;
                double dz = (pos.getZ() + 0.5) - cz;
                if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.campfireItemDistSq) {
                    renderState.facing = blockEntity.getBlockState().getValue(CampfireBlock.FACING);
                    renderState.items = List.of();
                    PulseOptStats.BANNER_CAMPFIRE_SAVED.inc();
                    ci.cancel();
                }
            }
        }
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/CampfireRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipEmptyCampfireSubmit(
            CampfireRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (renderState != null && (renderState.items == null || renderState.items.isEmpty())) {
            ci.cancel();
        }
    }
}
