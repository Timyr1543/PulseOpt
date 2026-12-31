package com.pulseopt.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ShelfRenderer;
import net.minecraft.client.renderer.blockentity.state.ShelfRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

/**
 * Pre-Extraction MC 26.2 Wooden Shelf LOD & Empty-Shelf Fast-Path (0.2.0-alpha):
 * - Skips ItemStackRenderState allocations & ItemModelResolver lookups BEFORE extraction for empty or distant shelves!
 * - The wooden shelf block itself remains 100% visible in the chunk mesh (safe floor >= 12m).
 */
@Mixin(ShelfRenderer.class)
public abstract class ShelfRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/level/block/entity/ShelfBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/ShelfRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;extractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void pulseopt$skipEmptyOrDistantShelfExtract(
            ShelfBlockEntity blockEntity,
            ShelfRenderState renderState,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || blockEntity == null || renderState == null) {
            return;
        }

        // 1. PURE ENGINE (0% visual loss): Empty shelf fast-path!
        NonNullList<ItemStack> items = blockEntity.getItems();
        boolean hasAnyItem = false;
        for (int i = 0, len = items.size(); i < len; i++) {
            if (!items.get(i).isEmpty()) {
                hasAnyItem = true;
                break;
            }
        }
        if (!hasAnyItem) {
            renderState.alignToBottom = blockEntity.getAlignItemsToBottom();
            renderState.facing = blockEntity.getBlockState().getValue(ShelfBlock.FACING);
            Arrays.fill(renderState.items, null);
            PulseOptStats.BE_EXTRACTS_SKIPPED.inc();
            ci.cancel();
            return;
        }

        // 2. Distant shelf inner-item LOD BEFORE ItemModelResolver!
        if (FrameThresholds.cullDistantShelfVaultItems && (cameraPos != null || AdaptiveFpsGovernor.hasCamera())) {
            BlockPos pos = blockEntity.getBlockPos();
            double cx = cameraPos != null ? cameraPos.x : AdaptiveFpsGovernor.getCamX();
            double cy = cameraPos != null ? cameraPos.y : AdaptiveFpsGovernor.getCamY();
            double cz = cameraPos != null ? cameraPos.z : AdaptiveFpsGovernor.getCamZ();
            double dx = (pos.getX() + 0.5) - cx;
            double dy = (pos.getY() + 0.5) - cy;
            double dz = (pos.getZ() + 0.5) - cz;
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.itemFrameItemDistSq) {
                renderState.alignToBottom = blockEntity.getAlignItemsToBottom();
                renderState.facing = blockEntity.getBlockState().getValue(ShelfBlock.FACING);
                Arrays.fill(renderState.items, null);
                PulseOptStats.MICRO_BE_LOD_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ShelfRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipEmptyShelfSubmit(
            ShelfRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (renderState != null && renderState.items != null) {
            for (int i = 0; i < renderState.items.length; i++) {
                if (renderState.items[i] != null) {
                    return;
                }
            }
            ci.cancel();
        }
    }
}
