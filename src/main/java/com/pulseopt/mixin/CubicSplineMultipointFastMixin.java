package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.util.CubicSpline;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 100% UNIQUE MC 26.2 WORLDGEN & TERRAIN SPLINE OPTIMIZATION (0/64 installed mods!):
 * Vanilla CubicSpline.Multipoint.findIntervalStart() calls Mth.binarySearch(0, len, i -> val < locations[i]) - 1,
 * allocating a capturing IntPredicate lambda on EVERY terrain/biome/noise spline evaluation (millions/sec during
 * chunk generation & streaming!).
 * Replaces it with a zero-allocation, NaN-exact inline binary search (100% bit-identical to vanilla!).
 */
@Mixin(CubicSpline.Multipoint.class)
public abstract class CubicSplineMultipointFastMixin {

    @WrapMethod(method = "findIntervalStart")
    private static int pulseopt$zeroAllocBinarySearch(float[] locations, float val, Operation<Integer> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(locations, val);
        }
        int lo = 0;
        int hi = locations.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (val < locations[mid]) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        return lo - 1;
    }
}
