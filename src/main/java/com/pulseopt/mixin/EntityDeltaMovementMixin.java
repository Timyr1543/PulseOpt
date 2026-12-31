package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha, Client + Server):
 * Eliminates 100,000+ new Vec3(0, 0, 0) and unchanged-velocity Vec3 heap allocations/sec
 * in Entity.setDeltaMovement(double, double, double) (e.g. LivingEntity.aiStep velocity zero-clamping!).
 */
@Mixin(Entity.class)
public abstract class EntityDeltaMovementMixin {
    @Shadow
    private Vec3 deltaMovement;

    @Inject(method = "setDeltaMovement(DDD)V", at = @At("HEAD"), cancellable = true)
    private void pulseopt$zeroAllocSetDeltaMovement(double x, double y, double z, CallbackInfo ci) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return;
        }
        Vec3 cur = this.deltaMovement;
        if (cur != null && cur.x == x && cur.y == y && cur.z == z) {
            PulseOptStats.VEC3_ALLOCS_SAVED.inc();
            ci.cancel();
            return;
        }
        if (x == 0.0 && y == 0.0 && z == 0.0) {
            this.deltaMovement = Vec3.ZERO;
            PulseOptStats.VEC3_ALLOCS_SAVED.inc();
            ci.cancel();
        }
    }
}
