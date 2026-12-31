package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pure client-side LivingEntity engine optimizations (0.3.0-alpha, 0-Volatile FrameThresholds):
 * 1. Eliminates pointless client-side spatial AABB entity-cramming queries (pushEntities).
 * 2. Eliminates pointless client-side riptide AABB queries (checkAutoSpinAttack) on remote entities.
 * 3. Skips potion swirl particle emission (tickEffects) for off-screen or distant (>20m) remote entities.
 * 4. Skips limb-swing walk animation math (calculateEntityAnimation) for off-screen remote non-player mobs.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityClientEngineMixin {

    @WrapOperation(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"
            )
    )
    private Vec3 pulseopt$zeroAllocStationaryScale(Vec3 vec, double factor, Operation<Vec3> original) {
        if (FrameThresholds.enabled && vec != null) {
            if (vec == Vec3.ZERO || (vec.x == 0.0 && vec.y == 0.0 && vec.z == 0.0)) {
                PulseOptStats.VEC3_ALLOCS_SAVED.inc();
                return Vec3.ZERO;
            }
        }
        return original.call(vec, factor);
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientPush(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.skipClientRemotePush) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide() && !(self instanceof LocalPlayer)) {
            PulseOptStats.PUSH_QUERIES_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "checkAutoSpinAttack", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientAutoSpinAttack(AABB oldBox, AABB newBox, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.skipClientRemotePush) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide() && !(self instanceof LocalPlayer)) {
            PulseOptStats.PUSH_QUERIES_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "tickEffects", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullOffScreenClientPotionEffects(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullOffScreenPotionEffects) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > 400.0 || (distSq > 36.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0))) {
            PulseOptStats.POTION_SPRINT_CULLED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "calculateEntityAnimation", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipOffScreenWalkAnim(boolean includeHeight, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullOffScreenWalkAnim) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
        if ((dx * dx + dy * dy + dz * dz) > 64.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0)) {
            PulseOptStats.WALK_ANIM_SKIPPED.inc();
            ci.cancel();
        }
    }
}
