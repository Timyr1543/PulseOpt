package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pure client-side engine optimizations for Entity (0.3.0-alpha, 0-Boxing @WrapMethod, 0-Volatile FrameThresholds):
 * 1. Skips redundant client-side applyEffectsFromBlocks() & applyEffectsFromBlocksForLastMovements() for remote entities.
 * 2. Skips redundant client-side updateFluidInteraction() FluidState chunk scans (aquatic mobs protected!).
 * 3. Skips redundant client-side Entity.isInWall() Stream/AABB/VoxelShape scans on remote entities.
 * 4. Skips off-screen/distant water splash & sprint particle bursts.
 */
@Mixin(Entity.class)
public abstract class EntityClientEngineMixin {

    @Inject(method = "applyEffectsFromBlocks()V", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientBlockEffects(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.skipClientRemoteBlockEffects) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || self.isVehicle()) {
            return;
        }
        PulseOptStats.BLOCK_EFFECTS_SKIPPED.inc();
        ci.cancel();
    }

    @Inject(method = "applyEffectsFromBlocksForLastMovements()V", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientLastMovementBlockEffects(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.skipClientRemoteBlockEffects) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || self.isVehicle()) {
            return;
        }
        PulseOptStats.BLOCK_EFFECTS_SKIPPED.inc();
        ci.cancel();
    }

    @WrapMethod(method = "updateFluidInteraction")
    private boolean pulseopt$skipRemoteClientFluids(Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.skipClientRemoteFluids) {
            Entity self = (Entity) (Object) this;
            if (self.level().isClientSide()
                    && !(self instanceof Player)
                    && !(self.getFirstPassenger() instanceof Player)
                    && !(self instanceof WaterAnimal)
                    && !(self instanceof AgeableWaterCreature)
                    && !(self instanceof Drowned)
                    && self.tickCount >= 5) {
                if (self instanceof Display
                        || (self instanceof ArmorStand stand && (stand.isMarker() || stand.isNoGravity()))
                        || (self instanceof ItemEntity item && item.onGround() && item.getDeltaMovement().lengthSqr() < 1.0E-4)) {
                    PulseOptStats.FLUID_SCANS_SKIPPED.inc();
                    return false;
                }
                if (AdaptiveFpsGovernor.hasCamera()) {
                    double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
                    double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
                    double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq > 256.0 || (distSq > 36.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0))) {
                        PulseOptStats.FLUID_SCANS_SKIPPED.inc();
                        return false;
                    }
                }
            }
        }
        return original.call();
    }

    @Inject(method = "spawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullOffScreenSprintParticles(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullOffScreenSprintParticles) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > 256.0 || (distSq > 36.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 2.5))) {
            PulseOptStats.POTION_SPRINT_CULLED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "doWaterSplashEffect", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullOffScreenWaterSplash(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.offScreenWaterSplashCull) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > 576.0 || (distSq > 64.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0))) {
            PulseOptStats.BREAK_SPLASH_CULLED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientUpdateSwimming(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.skipClientRemoteFluids) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (self.level().isClientSide() && !(self instanceof LocalPlayer)) {
            PulseOptStats.FLUID_SCANS_SKIPPED.inc();
            ci.cancel();
        }
    }

    @WrapMethod(method = "isInWall")
    private boolean pulseopt$skipRemoteClientWallCheck(Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.skipClientRemoteWallCheck) {
            Entity self = (Entity) (Object) this;
            if (self.level().isClientSide() && !(self instanceof LocalPlayer)) {
                PulseOptStats.WALL_CHECKS_SKIPPED.inc();
                return false;
            }
        }
        return original.call();
    }
}
