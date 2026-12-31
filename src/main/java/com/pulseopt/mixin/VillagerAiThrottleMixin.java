package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerAiThrottleMixin {

    @Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleIdleVillagerBrain(ServerLevel level, CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.idleVillagerThrottling) {
            return;
        }

        int interval = cfg.villagerThrottleInterval;
        if (interval <= 1) {
            return;
        }

        Villager self = (Villager) (Object) this;
        if (((self.tickCount + self.getId()) % interval) == 0) {
            return;
        }

        // Never throttle when trading, hurt, sleeping, or near a player
        if (self.isTrading() || self.hurtTime > 0 || self.isSleeping()) {
            return;
        }

        if (level.getNearestPlayer(self, cfg.villagerThrottleDistanceBlocks) == null) {
            PulseOptStats.VILLAGER_TICKS_SKIPPED.incrementAndGet();
            ci.cancel();
        }
    }
}
