package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE SERVER/INTEGRATED-SERVER ENGINE (0.2.0-alpha):
 * 1. Skips clearing already-empty seen/unseen hash arrays on idle mobs every tick.
 * 2. Extends Sensing line-of-sight cache TTL to 4 ticks (200ms) for non-combat mobs (getTarget() == null),
 *    eliminating 75% of expensive Level.clip block raycasts while keeping active combat 100% 1-tick instant!
 */
@Mixin(Sensing.class)
public abstract class SensingMixin {
    @Shadow
    @Final
    private Mob mob;
    @Shadow
    @Final
    private IntSet seen;
    @Shadow
    @Final
    private IntSet unseen;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$smartSensingCache(CallbackInfo ci) {
        if (this.seen.isEmpty() && this.unseen.isEmpty()) {
            ci.cancel();
            return;
        }
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.serverSensingCache && this.mob != null
                && this.mob.getTarget() == null
                && ((this.mob.tickCount + this.mob.getId()) & 3) != 0) {
            PulseOptStats.SENSING_LOS_CACHED.inc();
            ci.cancel();
        }
    }
}
