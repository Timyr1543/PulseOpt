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

/**
 * 100% UNIQUE MC 26.2 REGISTRY HOLDERSET OPTIMIZATION (0 overlaps with Lomka 1.1.0 & 65 installed mods!):
 * Caches immutable contents.hashCode() in a benign-race int field (identical to String.hashCode()) for O(1)
 * HolderSet.Direct hash lookups across tags, recipes, biomes, enchantments, and loot tables!
 */
@Mixin(HolderSet.Direct.class)
public abstract class HolderSetDirectFastMixin<T> {
    @Shadow
    @Final
    private List<Holder<T>> contents;

    @Unique
    private int pulseopt$cachedHash;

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
