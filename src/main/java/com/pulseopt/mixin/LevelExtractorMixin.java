package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.BlockEntityStateCache;
import com.pulseopt.client.DistantEntityStateCache;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * 1. Within-tick Temporal EntityRenderState reuse cache (DistantEntityStateCache) for stationary & distant mobs.
 * 2. Skips empty extractGizmos() drain (saves new ArrayList + Util.getMillis() + removeIf lambda every frame!).
 * 3. Caches crosshair BlockOutlineRenderState (50ms TTL + instant invalidation on block/level change).
 * 4. Replaces Util.getMillis() syscalls in extractVisibleBlockEntities & fast-exits empty block destroy pass.
 */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    private ClientLevel level;
    @Shadow
    @Final
    private SimpleGizmoCollector mainThreadGizmos;

    @Unique
    private long pulseopt$lastPosLong = Long.MIN_VALUE;
    @Unique
    private BlockState pulseopt$lastState = null;
    @Unique
    private boolean pulseopt$lastHighContrast = false;
    @Unique
    private long pulseopt$lastTimeMs = 0L;
    @Unique
    private BlockOutlineRenderState pulseopt$lastOutline = null;

    @WrapMethod(method = "extractEntity")
    private EntityRenderState pulseopt$temporalEntityExtract(
            Entity entity,
            float partialTick,
            Operation<EntityRenderState> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.temporalEntityCache
                || entity == null || !AdaptiveFpsGovernor.hasCamera()) {
            return original.call(entity, partialTick);
        }
        double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        Entity crosshair = this.minecraft != null ? this.minecraft.crosshairPickEntity : null;
        if (!DistantEntityStateCache.isEligible(entity, crosshair, distSq)) {
            return original.call(entity, partialTick);
        }
        long nowMs = AdaptiveFpsGovernor.getFrameTimeMs();
        EntityRenderState cached = DistantEntityStateCache.get(entity, partialTick, distSq, nowMs);
        if (cached != null) {
            PulseOptStats.TEMPORAL_ENTITIES_CACHED.inc();
            return cached;
        }
        EntityRenderState extracted = original.call(entity, partialTick);
        if (extracted != null) {
            DistantEntityStateCache.put(entity, extracted, nowMs);
        }
        return extracted;
    }

    @Inject(method = "extractGizmos", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipEmptyGizmoDrain(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline || this.minecraft == null) {
            return;
        }
        if (this.mainThreadGizmos.getGizmos().isEmpty() && this.minecraft.getPerTickGizmos().isEmpty()) {
            IntegratedServer server = this.minecraft.getSingleplayerServer();
            if (server == null || server.getPerTickGizmos().isEmpty()) {
                PulseOptStats.SYSCALLS_SAVED.inc();
                ci.cancel();
            }
        }
    }

    @WrapOperation(
            method = "extractVisibleBlockEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/Util;getMillis()J"
            )
    )
    private long pulseopt$cachedFrameMillisForBeVisibility(Operation<Long> original) {
        if (FrameThresholds.enabled) {
            PulseOptStats.SYSCALLS_SAVED.inc();
            return AdaptiveFpsGovernor.getFrameTimeMs();
        }
        return original.call();
    }

    @Inject(method = "extractBlockDestroyAnimation", at = @At("HEAD"), cancellable = true)
    private void pulseopt$fastExitEmptyBlockDestroy(Camera camera, LevelRenderState renderState, CallbackInfo ci) {
        if (FrameThresholds.enabled && this.level != null && this.level.destructionProgress().isEmpty()) {
            if (!renderState.blockBreakingRenderStates.isEmpty()) {
                renderState.blockBreakingRenderStates.clear();
            }
            ci.cancel();
        }
    }

    @WrapMethod(method = "extractBlockOutline")
    private void pulseopt$cachedBlockOutline(
            Camera camera,
            LevelRenderState renderState,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.blockOutlineCache || SharedConstants.DEBUG_SHAPES
                || this.level == null || this.minecraft == null) {
            original.call(camera, renderState);
            return;
        }
        HitResult hit = this.minecraft.hitResult;
        if (!(hit instanceof BlockHitResult bhr) || bhr.getType() == HitResult.Type.MISS) {
            this.pulseopt$lastOutline = null;
            original.call(camera, renderState);
            return;
        }
        BlockPos pos = bhr.getBlockPos();
        if (pos == null) {
            original.call(camera, renderState);
            return;
        }
        long posLong = pos.asLong();
        BlockState state = this.level.getBlockState(pos);
        boolean hc = FrameThresholds.highContrastBlockOutline;
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        if (this.pulseopt$lastOutline != null
                && posLong == this.pulseopt$lastPosLong
                && state == this.pulseopt$lastState
                && hc == this.pulseopt$lastHighContrast
                && (now - this.pulseopt$lastTimeMs) < 50L) {
            renderState.blockOutlineRenderState = this.pulseopt$lastOutline;
            PulseOptStats.OUTLINE_CACHE_HITS.inc();
            return;
        }

        original.call(camera, renderState);

        BlockOutlineRenderState result = renderState.blockOutlineRenderState;
        if (result == null) {
            this.pulseopt$lastOutline = null;
        } else {
            BlockPos resPos = result.pos();
            this.pulseopt$lastPosLong = resPos.asLong();
            this.pulseopt$lastState = this.level.getBlockState(resPos);
            this.pulseopt$lastHighContrast = result.highContrast();
            this.pulseopt$lastTimeMs = now;
            this.pulseopt$lastOutline = result;
        }
    }

    @Inject(method = "setLevel", at = @At("HEAD"))
    private void pulseopt$clearOutlineOnLevelChange(ClientLevel level, CallbackInfo ci) {
        this.pulseopt$lastOutline = null;
        this.pulseopt$lastState = null;
        this.pulseopt$lastPosLong = Long.MIN_VALUE;
        BlockEntityStateCache.clearNow();
        DistantEntityStateCache.clearNow();
    }

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void pulseopt$clearOutlineOnBlockChange(BlockPos pos, int flags, CallbackInfo ci) {
        if (pos != null) {
            long posLong = pos.asLong();
            if (posLong == this.pulseopt$lastPosLong) {
                this.pulseopt$lastOutline = null;
            }
            BlockEntityStateCache.invalidatePosAndNeighbors(pos.getX(), pos.getY(), pos.getZ());
        }
    }
}
