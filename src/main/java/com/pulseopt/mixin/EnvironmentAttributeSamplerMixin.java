package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.EnvAttrCache;
import net.minecraft.world.attribute.SpatialAttributeInterpolator;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha):
 * Lock-free tear-free positional frame cache for EnvironmentAttributeSystem$ValueSampler.
 * Uses @WrapMethod (ZERO LocalBooleanRef, ZERO CallbackInfoReturnable, 16x batched counter!).
 */
@Mixin(targets = "net.minecraft.world.attribute.EnvironmentAttributeSystem$ValueSampler")
public abstract class EnvironmentAttributeSamplerMixin {
    @Shadow
    @Final
    private boolean isAffectedByPosition;

    @Shadow
    private int cacheTickId;

    @Unique
    private volatile EnvAttrCache.Sample pulseopt$lastSample;

    @WrapMethod(method = "getValue")
    private Object pulseopt$cachedPositionalAttribute(
            Vec3 pos,
            SpatialAttributeInterpolator interpolator,
            Operation<Object> original
    ) {
        if (!PulseOptConfig.FAST_ENV_ATTR_CACHE || !this.isAffectedByPosition || pos == null || interpolator != null) {
            return original.call(pos, interpolator);
        }
        EnvAttrCache.Sample s = this.pulseopt$lastSample;
        if (s != null
                && s.tickId() == this.cacheTickId
                && Math.abs(pos.x - s.x()) < 0.2
                && Math.abs(pos.y - s.y()) < 0.2
                && Math.abs(pos.z - s.z()) < 0.2) {
            PulseOptStats.ENV_ATTRS_CACHED.inc();
            return s.value();
        }
        Object val = original.call(pos, interpolator);
        if (val != null) {
            this.pulseopt$lastSample = new EnvAttrCache.Sample(this.cacheTickId, pos.x, pos.y, pos.z, val);
        }
        return val;
    }
}
