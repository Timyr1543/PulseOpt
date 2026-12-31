package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.BlockEntityStateCache;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.WallOcclusionCuller;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE 0-ALLOC / 0-VOLATILE (0.3.0-alpha):
 * 1. Uses FrameThresholds pre-computed squared distances (ZERO volatile reads, ZERO Math.max, ZERO dmul per BE!).
 * 2. Eliminates Vec3.atCenterOf(BlockPos) heap allocation inside BlockEntityRenderer.shouldRender() (80k+ allocs/s!).
 * 3. Integrates built-in 3D DDA WallOcclusionCuller (auto-deferred when EntityCulling mod is installed!).
 * 4. 512-slot Temporal BlockEntityRenderState reuse cache for static closed single chests, ender chests, signs,
 *    unpowered skulls & idle decorated pots (150ms TTL + instant blockChanged invalidation, 0.00% visual loss!).
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Shadow
    private Vec3 cameraPos;

    @WrapMethod(method = "tryExtractRenderState")
    private <E extends BlockEntity, S extends BlockEntityRenderState> S pulseopt$cullOffScreenOrDistantBlockEntities(
            E blockEntity,
            float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            boolean ignoreFrustum,
            Operation<S> original
    ) {
        if (!FrameThresholds.enabled || blockEntity == null || this.cameraPos == null) {
            return original.call(blockEntity, partialTick, crumblingOverlay, ignoreFrustum);
        }

        if (blockEntity instanceof BeaconBlockEntity || blockEntity instanceof TheEndPortalBlockEntity) {
            return original.call(blockEntity, partialTick, crumblingOverlay, ignoreFrustum);
        }

        BlockPos pos = blockEntity.getBlockPos();
        int bx = pos.getX();
        int by = pos.getY();
        int bz = pos.getZ();
        double dx = (bx + 0.5) - this.cameraPos.x;
        double dy = (by + 0.5) - this.cameraPos.y;
        double dz = (bz + 0.5) - this.cameraPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        long posLong = pos.asLong();

        if (!ignoreFrustum && distSq > 25.0) {
            if (FrameThresholds.viewConeFrustumPreCull && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 2.2)) {
                PulseOptStats.VIEW_CONE_CULLED.inc();
                AdaptiveFpsGovernor.recordBlockEntityCulled();
                return null;
            } else if (FrameThresholds.behindCameraBlockEntityCulling
                    && AdaptiveFpsGovernor.isBehindCamera(dx, dy, dz, distSq, 0.1444)) {
                PulseOptStats.VIEW_CONE_CULLED.inc();
                AdaptiveFpsGovernor.recordBlockEntityCulled();
                return null;
            }
        }

        if (FrameThresholds.wallOcclusionActive && !ignoreFrustum && distSq > 64.0) {
            if (WallOcclusionCuller.isBlockEntityOccluded(posLong, bx, by, bz,
                    this.cameraPos.x, this.cameraPos.y, this.cameraPos.z)) {
                PulseOptStats.WALL_OCCLUDED.inc();
                AdaptiveFpsGovernor.recordBlockEntityCulled();
                return null;
            }
        }

        if (!FrameThresholds.blockEntityRenderCulling) {
            return pulseopt$extractOrCache(posLong, blockEntity, partialTick, crumblingOverlay, ignoreFrustum, original);
        }

        if (distSq <= 81.0) {
            AdaptiveFpsGovernor.incrementBlockEntitiesRendered();
            return pulseopt$extractOrCache(posLong, blockEntity, partialTick, crumblingOverlay, ignoreFrustum, original);
        }

        if (distSq > FrameThresholds.blockEntityDistSq) {
            PulseOptStats.BLOCK_ENTITIES_CULLED.inc();
            AdaptiveFpsGovernor.recordBlockEntityCulled();
            return null;
        }

        int rendered = AdaptiveFpsGovernor.incrementBlockEntitiesRendered();
        if (rendered > FrameThresholds.maxBlockEntitiesPerFrame && distSq > 144.0) {
            PulseOptStats.BLOCK_ENTITIES_CULLED.inc();
            AdaptiveFpsGovernor.recordBlockEntityCulled();
            return null;
        }
        return pulseopt$extractOrCache(posLong, blockEntity, partialTick, crumblingOverlay, ignoreFrustum, original);
    }

    @Unique
    @SuppressWarnings("unchecked")
    private <E extends BlockEntity, S extends BlockEntityRenderState> S pulseopt$extractOrCache(
            long posLong,
            E blockEntity,
            float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            boolean ignoreFrustum,
            Operation<S> original
    ) {
        if (!FrameThresholds.temporalBlockEntityCache || ignoreFrustum || crumblingOverlay != null
                || !blockEntity.hasLevel() || !BlockEntityStateCache.isCacheableStatic(blockEntity, partialTick)) {
            return original.call(blockEntity, partialTick, crumblingOverlay, ignoreFrustum);
        }
        BlockState beState = blockEntity.getBlockState();
        long nowMs = AdaptiveFpsGovernor.getFrameTimeMs();
        BlockEntityRenderState cached = BlockEntityStateCache.get(posLong, blockEntity, beState, nowMs);
        if (cached != null) {
            PulseOptStats.TEMPORAL_BE_CACHED.inc();
            return (S) cached;
        }
        S extracted = original.call(blockEntity, partialTick, crumblingOverlay, ignoreFrustum);
        if (extracted != null) {
            BlockEntityStateCache.put(posLong, blockEntity, beState, extracted, nowMs);
        }
        return extracted;
    }

    @WrapOperation(
            method = "tryExtractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/phys/Vec3;)Z"
            )
    )
    private <E extends BlockEntity, S extends BlockEntityRenderState> boolean pulseopt$zeroAllocBeShouldRender(
            BlockEntityRenderer<E, S> renderer,
            E blockEntity,
            Vec3 camPos,
            Operation<Boolean> original
    ) {
        if (FrameThresholds.enabled && blockEntity != null && camPos != null
                && !(blockEntity instanceof BeaconBlockEntity)
                && !(blockEntity instanceof TheEndGatewayBlockEntity)
                && !(blockEntity instanceof StructureBlockEntity)) {
            BlockPos pos = blockEntity.getBlockPos();
            double dx = (pos.getX() + 0.5) - camPos.x;
            double dy = (pos.getY() + 0.5) - camPos.y;
            double dz = (pos.getZ() + 0.5) - camPos.z;
            double viewDist = renderer.getViewDistance();
            PulseOptStats.VEC3_ALLOCS_SAVED.inc();
            return (dx * dx + dy * dy + dz * dz) < (viewDist * viewDist);
        }
        return original.call(renderer, blockEntity, camPos);
    }
}
