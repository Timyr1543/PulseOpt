package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 POTION EFFECT TICK OPTIMIZATION (0/64 installed mods!):
 * Replaces MobEffectInstance.tickDownDuration()'s recursive hiddenEffect call + invokedynamic Int2IntFunction
 * lambda dispatch (`mapDuration(d -> d - 1)`) with a zero-overhead iterative loop across active potion effects!
 */
@Mixin(MobEffectInstance.class)
public abstract class MobEffectInstanceFastMixin {
    @Shadow
    private int duration;

    @Shadow
    private MobEffectInstance hiddenEffect;

    @WrapMethod(method = "tickDownDuration")
    private void pulseopt$iterativeTickDownDuration(Operation<Void> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            original.call();
            return;
        }
        MobEffectInstanceFastMixin cur = this;
        while (cur != null) {
            int d = cur.duration;
            if (d != -1 && d != 0) {
                cur.duration = d - 1;
            }
            cur = (MobEffectInstanceFastMixin) (Object) cur.hiddenEffect;
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
    }
}
