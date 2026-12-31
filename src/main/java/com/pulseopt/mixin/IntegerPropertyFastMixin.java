package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.PropertyParseHelper;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * 100% UNIQUE MC 26.2 BLOCKSTATE PROPERTY PARSE OPTIMIZATION (0/64 installed mods!):
 * 1. Pre-caches immutable Optional<Integer> wrappers for every valid value in [min..max] (for ranges <= 256).
 * 2. Parses non-negative ASCII integers without throwing NumberFormatException stack traces on invalid inputs!
 */
@Mixin(IntegerProperty.class)
public abstract class IntegerPropertyFastMixin {
    @Shadow
    @Final
    private int min;

    @Shadow
    @Final
    private int max;

    @Unique
    private Optional<Integer>[] pulseopt$optionals;

    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("TAIL"))
    private void pulseopt$buildOptionalCache(String name, int min, int max, CallbackInfo ci) {
        int range = max - min + 1;
        if (range > 0 && range <= 256) {
            Optional<Integer>[] arr = new Optional[range];
            for (int i = 0; i < range; i++) {
                arr[i] = Optional.of(min + i);
            }
            this.pulseopt$optionals = arr;
        }
    }

    @WrapMethod(method = "getValue")
    private Optional<Integer> pulseopt$zeroAllocGetValue(String value, Operation<Optional<Integer>> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(value);
        }
        int parsed = PropertyParseHelper.parseFastNonNegative(value);
        if (parsed == -2) {
            return original.call(value);
        }
        if (parsed < this.min || parsed > this.max) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return Optional.empty();
        }
        Optional<Integer>[] arr = this.pulseopt$optionals;
        if (arr != null) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return arr[parsed - this.min];
        }
        return Optional.of(parsed);
    }
}
