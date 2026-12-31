package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Optional;

/**
 * 100% UNIQUE MC 26.2 BLOCKSTATE PROPERTY PARSE OPTIMIZATION (0/64 installed mods!):
 * Replaces BooleanProperty.getValue(String)'s String-hash switch + fresh Optional.of(Boolean) allocation
 * with pre-allocated immutable Optional<Boolean> constants!
 */
@Mixin(BooleanProperty.class)
public abstract class BooleanPropertyFastMixin {
    @Unique
    private static final Optional<Boolean> PULSEOPT_TRUE = Optional.of(Boolean.TRUE);

    @Unique
    private static final Optional<Boolean> PULSEOPT_FALSE = Optional.of(Boolean.FALSE);

    @WrapMethod(method = "getValue")
    private Optional<Boolean> pulseopt$zeroAllocGetValue(String value, Operation<Optional<Boolean>> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(value);
        }
        if ("true".equals(value)) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return PULSEOPT_TRUE;
        }
        if ("false".equals(value)) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return PULSEOPT_FALSE;
        }
        return Optional.empty();
    }
}
