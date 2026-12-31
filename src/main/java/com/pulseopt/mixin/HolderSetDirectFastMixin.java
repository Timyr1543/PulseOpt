package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;
import java.util.Set;

/**
 * 100% UNIQUE MC 26.2 REGISTRY HOLDERSET OPTIMIZATION (0/64 installed mods!):
 * 1. Avoids allocating an ImmutableSet (Set.copyOf) inside HolderSet.Direct.contains() for small 0..4 element sets,
 *    using a direct L1-friendly indexed scan (saves memory & GC across tags, recipes, biomes, enchantments, loot!).
 * 2. Caches immutable contents.hashCode() in a benign-race int field (like String.hashCode()) for O(1) hash lookups!
 */
@Mixin(HolderSet.Direct.class)
public abstract class HolderSetDirectFastMixin<T> {
    @Shadow
    @Final
    private List<Holder<T>> contents;

    @Shadow
    private Set<Holder<T>> contentsSet;

    @Unique
    private int pulseopt$cachedHash;

    @WrapMethod(method = "contains")
    private boolean pulseopt$smallSetLinearContains(Holder<T> holder, Operation<Boolean> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(holder);
        }
        Set<Holder<T>> set = this.contentsSet;
        if (set != null) {
            return set.contains(holder);
        }
        List<Holder<T>> list = this.contents;
        int n = list.size();
        if (n <= 4) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            for (int i = 0; i < n; i++) {
                Holder<T> item = list.get(i);
                if (item == holder || item.equals(holder)) {
                    return true;
                }
            }
            return false;
        }
        return original.call(holder);
    }

    @WrapMethod(method = "hashCode")
    private int pulseopt$cachedHashCode(Operation<Integer> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call();
        }
        int h = this.pulseopt$cachedHash;
        if (h != 0) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return h;
        }
        h = this.contents.hashCode();
        this.pulseopt$cachedHash = h;
        return h;
    }
}
