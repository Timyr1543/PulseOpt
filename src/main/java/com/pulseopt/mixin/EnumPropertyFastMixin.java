package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 100% UNIQUE MC 26.2 BLOCKSTATE PROPERTY PARSE OPTIMIZATION (0/64 installed mods!):
 * Pre-caches immutable Optional<T> wrappers by enum ordinal during EnumProperty construction so
 * EnumProperty.getValue(String) allocates ZERO Optional instances during blockstate/NBT/model/command parsing!
 */
@Mixin(EnumProperty.class)
public abstract class EnumPropertyFastMixin<T extends Enum<T> & StringRepresentable> {
    @Shadow
    @Final
    private List<T> values;

    @Shadow
    @Final
    private Map<String, T> names;

    @Shadow
    @Final
    private int[] ordinalToIndex;

    @Unique
    private Optional<T>[] pulseopt$optionals;

    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("TAIL"))
    private void pulseopt$buildOptionalCache(String name, Class<T> clazz, List<T> values, CallbackInfo ci) {
        int cap = this.ordinalToIndex.length;
        Optional<T>[] arr = new Optional[cap];
        List<T> vals = this.values;
        for (int i = 0, n = vals.size(); i < n; i++) {
            T v = vals.get(i);
            int ord = v.ordinal();
            if (ord >= 0 && ord < cap) {
                arr[ord] = Optional.of(v);
            }
        }
        this.pulseopt$optionals = arr;
    }

    @WrapMethod(method = "getValue")
    private Optional<T> pulseopt$zeroAllocGetValue(String value, Operation<Optional<T>> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(value);
        }
        T found = this.names.get(value);
        if (found == null) {
            return Optional.empty();
        }
        Optional<T>[] arr = this.pulseopt$optionals;
        if (arr != null) {
            int ord = found.ordinal();
            if (ord >= 0 && ord < arr.length) {
                Optional<T> opt = arr[ord];
                if (opt != null) {
                    PulseOptStats.ATTR_ALLOCS_SAVED.inc();
                    return opt;
                }
            }
        }
        return Optional.of(found);
    }
}
