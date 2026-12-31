package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Throttles server-side entity cramming pushEntities() spatial lookups for distant mobs (>24m from players).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityServerEngineMixin {

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleDistantServerPush(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.serverDistantPushThrottle) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self.level() instanceof ServerLevel serverLevel) || self instanceof Player) {
            return;
        }
        if (((self.tickCount + self.getId()) & 1) == 0) {
            return;
        }
        if (serverLevel.getNearestPlayer(self, 24.0) == null) {
            PulseOptStats.PUSH_QUERIES_SKIPPED.incrementAndGet();
            ci.cancel();
        }
    }
}
