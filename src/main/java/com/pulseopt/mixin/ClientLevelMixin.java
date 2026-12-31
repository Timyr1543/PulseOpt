package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Deque;
import java.util.function.BooleanSupplier;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Shadow
    @Final
    private Deque<Runnable> lightUpdateQueue;

    @Unique
    private int pulseopt$tickCounter = 0;
    @Unique
    private int pulseopt$particlesThisTick = 0;

    @Inject(method = "pollLightUpdates", at = @At("HEAD"), cancellable = true)
    private void pulseopt$timeBudgetLightUpdates(CallbackInfo ci) {
        if (!PulseOptConfig.FAST_ENABLED || this.lightUpdateQueue == null) {
            return;
        }
        int size = this.lightUpdateQueue.size();
        if (size < 80) {
            return;
        }
        if (!PulseOptConfig.get().smoothLightUpdateBudget) {
            return;
        }
        long startNs = System.nanoTime();
        long budgetNs = (size > 6000) ? 2_500_000L : 1_000_000L;
        int maxCount = (size < 1000) ? Math.max(10, size / 10) : Math.max(24, size / 10);
        int ran = 0;
        while (ran < maxCount) {
            Runnable task = this.lightUpdateQueue.poll();
            if (task == null) {
                break;
            }
            task.run();
            ran++;
            if (ran >= 10 && (ran & 3) == 0 && (System.nanoTime() - startNs) >= budgetNs) {
                PulseOptStats.LIGHT_UPDATES_PACED.inc();
                break;
            }
        }
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void pulseopt$onTickStart(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        this.pulseopt$tickCounter++;
        this.pulseopt$particlesThisTick = 0;
    }

    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void pulseopt$optimizeClientEntityTick(Entity entity, CallbackInfo ci) {
        if (!FrameThresholds.enabled || entity == null) {
            return;
        }

        if (entity instanceof Player
                || entity instanceof Projectile
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity.isVehicle()
                || entity.isPassenger()) {
            return;
        }

        int staggered = this.pulseopt$tickCounter + entity.getId();

        // 1. PURE ENGINE: Static ArmorStand holograms & Display entities run at 1/16 rate
        if (FrameThresholds.staticDecorationTickSkip && entity.tickCount >= 10) {
            boolean isActuallyMoving = entity.isInterpolating()
                    || Math.abs(entity.getX() - entity.xo) > 1.0E-4
                    || Math.abs(entity.getY() - entity.yo) > 1.0E-4
                    || Math.abs(entity.getZ() - entity.zo) > 1.0E-4
                    || Math.abs(entity.getYRot() - entity.yRotO) > 0.05f
                    || Math.abs(entity.getXRot() - entity.xRotO) > 0.05f
                    || entity.getDeltaMovement().lengthSqr() >= 1.0E-5;

            if (!isActuallyMoving) {
                if (entity instanceof Display) {
                    if ((staggered & 15) != 0) {
                        PulseOptStats.STATIC_DECOR_TICKS_SKIPPED.inc();
                        ci.cancel();
                        return;
                    }
                } else if (entity instanceof ArmorStand stand) {
                    boolean hasHeldWeapon = !stand.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                            || !stand.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty();
                    boolean tooClose = false;
                    if (AdaptiveFpsGovernor.hasCamera()) {
                        double sdx = stand.getX() - AdaptiveFpsGovernor.getCamX();
                        double sdy = stand.getY() - AdaptiveFpsGovernor.getCamY();
                        double sdz = stand.getZ() - AdaptiveFpsGovernor.getCamZ();
                        tooClose = (sdx * sdx + sdy * sdy + sdz * sdz) <= 196.0;
                    }
                    if (!hasHeldWeapon && !tooClose
                            && (stand.isMarker() || stand.isNoGravity() || stand.isInvisible())
                            && stand.hurtTime <= 0
                            && (staggered & 15) != 0) {
                        PulseOptStats.STATIC_DECOR_TICKS_SKIPPED.inc();
                        ci.cancel();
                        return;
                    }
                }
            }
        }

        // 2. PURE ENGINE: Distant/stationary ExperienceOrb client tick skip (100% unique — skips noCollision + fluid + move scans on XP farms!)
        if (FrameThresholds.stationaryItemTickSkip
                && entity instanceof ExperienceOrb orb
                && orb.tickCount > 5 && !orb.isInterpolating() && (staggered & 3) != 0) {
            if (AdaptiveFpsGovernor.hasCamera()) {
                double ox = orb.getX() - AdaptiveFpsGovernor.getCamX();
                double oy = orb.getY() - AdaptiveFpsGovernor.getCamY();
                double oz = orb.getZ() - AdaptiveFpsGovernor.getCamZ();
                double odistSq = ox * ox + oy * oy + oz * oz;
                if (odistSq > 100.0 || (orb.onGround() && odistSq > 36.0 && orb.getDeltaMovement().lengthSqr() < 1.0E-4)) {
                    PulseOptStats.STATIC_DECOR_TICKS_SKIPPED.inc();
                    ci.cancel();
                    return;
                }
            }
        }

        // Protect moving/interpolating invisible ArmorStands (flying Bonemerangs / SkyBlock Pets)
        if (entity instanceof ArmorStand stand && stand.isInvisible()
                && (stand.isInterpolating()
                || !stand.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty())) {
            return;
        }

        if (!FrameThresholds.clientEntityTickThrottling) {
            return;
        }

        int interval = FrameThresholds.clientEntityTickInterval;
        if (interval <= 1) {
            return;
        }

        if (!AdaptiveFpsGovernor.hasCamera()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || (staggered % interval) == 0) {
                return;
            }
            if (entity.distanceToSqr(mc.player) > FrameThresholds.clientEntityTickDistSq) {
                PulseOptStats.CLIENT_ENTITY_TICKS_SKIPPED.inc();
                ci.cancel();
            }
            return;
        }

        double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
        double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
        double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;

        if (FrameThresholds.behindCameraTickBoost && distSq > 36.0
                && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0)) {
            int offScreenInterval = interval * 2;
            if ((staggered % offScreenInterval) != 0) {
                PulseOptStats.CLIENT_ENTITY_TICKS_SKIPPED.inc();
                ci.cancel();
                return;
            }
        }

        if ((staggered % interval) == 0) {
            return;
        }

        if (distSq > FrameThresholds.clientEntityTickDistSq) {
            PulseOptStats.CLIENT_ENTITY_TICKS_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullOffScreenDestroyParticles(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.offScreenBlockBreakCull
                || pos == null || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
        double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
        double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
        if ((dx * dx + dy * dy + dz * dz) > 100.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 2.5)) {
            PulseOptStats.BREAK_SPLASH_CULLED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "addBreakingBlockEffect", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullOffScreenBreakingParticles(BlockPos pos, Direction side, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.offScreenBlockBreakCull
                || pos == null || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }
        double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
        double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
        double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
        if ((dx * dx + dy * dy + dz * dz) > 100.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 2.5)) {
            PulseOptStats.BREAK_SPLASH_CULLED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleAnimateTick(int posX, int posY, int posZ, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.animateTickThrottling) {
            return;
        }
        int interval = FrameThresholds.animateTickInterval;
        if (interval > 1 && (this.pulseopt$tickCounter % interval) != 0) {
            PulseOptStats.ANIMATE_TICKS_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "doAnimateTick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipOuterAmbientScan(
            int posX, int posY, int posZ, int range,
            RandomSource random, Block block, BlockPos.MutableBlockPos blockPos,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastAmbientBlockScan && range > 16) {
            PulseOptStats.AMBIENT_SCANS_SKIPPED.inc();
            ci.cancel();
        }
    }

    @Inject(method = "doAddParticle", at = @At("HEAD"), cancellable = true)
    private void pulseopt$budgetParticles(
            ParticleOptions options,
            boolean overrideLimiter,
            boolean alwaysShow,
            double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.particleBudget) {
            return;
        }

        if (overrideLimiter || alwaysShow) {
            return;
        }

        if (FrameThresholds.cullAmbientParticles && options != null && pulseopt$isAmbientSpam(options.getType())) {
            PulseOptStats.PARTICLES_CULLED.inc();
            ci.cancel();
            return;
        }

        if (this.pulseopt$particlesThisTick >= FrameThresholds.effectiveMaxParticlesPerTick) {
            PulseOptStats.PARTICLES_CULLED.inc();
            ci.cancel();
            return;
        }

        if (AdaptiveFpsGovernor.hasCamera()) {
            double dx = x - AdaptiveFpsGovernor.getCamX();
            double dy = y - AdaptiveFpsGovernor.getCamY();
            double dz = z - AdaptiveFpsGovernor.getCamZ();
            double distSq = dx * dx + dy * dy + dz * dz;

            if (FrameThresholds.viewConeFrustumPreCull && distSq > 64.0
                    && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0)) {
                PulseOptStats.PARTICLES_CULLED.inc();
                ci.cancel();
                return;
            }

            if (distSq > FrameThresholds.particleMaxDistSq) {
                PulseOptStats.PARTICLES_CULLED.inc();
                ci.cancel();
                return;
            }
        }

        this.pulseopt$particlesThisTick++;
    }

    @Unique
    private static boolean pulseopt$isAmbientSpam(ParticleType<?> type) {
        return type == ParticleTypes.MYCELIUM
                || type == ParticleTypes.ASH
                || type == ParticleTypes.WHITE_ASH
                || type == ParticleTypes.CRIMSON_SPORE
                || type == ParticleTypes.WARPED_SPORE
                || type == ParticleTypes.SPORE_BLOSSOM_AIR
                || type == ParticleTypes.FALLING_SPORE_BLOSSOM
                || type == ParticleTypes.UNDERWATER
                || type == ParticleTypes.BUBBLE
                || type == ParticleTypes.BUBBLE_POP
                || type == ParticleTypes.BUBBLE_COLUMN_UP
                || type == ParticleTypes.DRIPPING_WATER
                || type == ParticleTypes.DRIPPING_LAVA
                || type == ParticleTypes.DRIPPING_DRIPSTONE_WATER
                || type == ParticleTypes.FALLING_DRIPSTONE_WATER
                || type == ParticleTypes.DRIPPING_DRIPSTONE_LAVA
                || type == ParticleTypes.FALLING_DRIPSTONE_LAVA
                || type == ParticleTypes.CHERRY_LEAVES
                || type == ParticleTypes.PALE_OAK_LEAVES
                || type == ParticleTypes.TINTED_LEAVES
                || type == ParticleTypes.RAIN
                || type == ParticleTypes.SMOKE
                || type == ParticleTypes.CAMPFIRE_COSY_SMOKE;
    }
}
