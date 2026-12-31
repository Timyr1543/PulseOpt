package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMergeMixin {
    @Shadow
    private int count;

    @Shadow
    public abstract int getValue();

    @Inject(method = "tick", at = @At("TAIL"))
    private void pulseopt$fastMergeNearbyOrbs(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.xpOrbFastMerge) {
            return;
        }

        ExperienceOrb self = (ExperienceOrb) (Object) this;
        // BUGFIX v10.0: Let newly spawned orbs settle for 10 ticks, check isAlive(), and support partial merges!
        if (!self.isAlive() || self.tickCount <= 10 || !(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (((self.tickCount + self.getId()) % 10) != 0 || this.count >= 100) {
            return;
        }

        double r = cfg.xpOrbMergeRadius;
        AABB box = self.getBoundingBox().inflate(r);
        int myValue = this.getValue();

        List<ExperienceOrb> nearby = serverLevel.getEntitiesOfClass(
                ExperienceOrb.class,
                box,
                other -> other != self && other.isAlive() && other.getValue() == myValue
        );

        for (ExperienceOrb other : nearby) {
            ExperienceOrbMergeMixin otherMixin = (ExperienceOrbMergeMixin) (Object) other;
            int space = 100 - this.count;
            if (space <= 0) {
                break;
            }
            if (otherMixin.count <= space) {
                this.count += otherMixin.count;
                other.discard();
                PulseOptStats.XP_ORBS_MERGED.inc();
            } else {
                this.count = 100;
                otherMixin.count -= space;
                PulseOptStats.XP_ORBS_MERGED.inc();
                break;
            }
        }
    }
}
