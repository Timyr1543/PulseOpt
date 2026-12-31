package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE TPS (0.2.0-alpha):
 * Throttles Mob.checkDespawn() player-distance scans to 1/4 rate (cuts redundant nearest-player scans by 75%!).
 * Always runs normally during the first 20 ticks after spawn and immediately on PEACEFUL difficulty!
 */
@Mixin(Mob.class)
public abstract class MobDespawnThrottleMixin {

    @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleDespawnScan(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.serverMobDespawnThrottle) {
            return;
        }
        Mob self = (Mob) (Object) this;
        if (self.level().getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }
        if (self.tickCount > 20 && ((self.tickCount + self.getId()) & 3) != 0) {
            PulseOptStats.MOB_DESPAWN_SKIPPED.inc();
            ci.cancel();
        }
    }
}
