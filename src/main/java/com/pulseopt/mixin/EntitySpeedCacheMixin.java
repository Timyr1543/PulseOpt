package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha — Client + Server!):
 * Uses @WrapMethod (ZERO CallbackInfo, 16x batched counter!) to eliminate new Vec3(0,0,0) allocations
 * on every tick for every stationary entity!
 */
@Mixin(Entity.class)
public abstract class EntitySpeedCacheMixin {
    @Shadow
    private Vec3 lastKnownPosition;

    @Shadow
    private Vec3 lastKnownSpeed;

    @Shadow
    public abstract Vec3 position();

    @WrapMethod(method = "computeSpeed")
    private void pulseopt$fastStationaryComputeSpeed(Operation<Void> original) {
        if (PulseOptConfig.FAST_SPEED_CACHE) {
            Vec3 cur = this.position();
            if (cur != null && this.lastKnownPosition == cur) {
                this.lastKnownSpeed = Vec3.ZERO;
                PulseOptStats.SPEED_ALLOCS_SAVED.inc();
                return;
            }
        }
        original.call();
    }
}
