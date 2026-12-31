package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.BiomeLookupCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha):
 * Zero-allocation 64-slot ThreadLocal Voronoi Biome Cache for live Level.getBiome(BlockPos) queries.
 * Uses @WrapMethod (ZERO LocalBooleanRef, ZERO CallbackInfoReturnable, ZERO double-injection overhead!).
 */
@Mixin(BiomeManager.class)
public abstract class BiomeManagerMixin {
    @Shadow
    @Final
    private BiomeManager.NoiseBiomeSource noiseBiomeSource;

    @Shadow
    @Final
    private long biomeZoomSeed;

    @WrapMethod(method = "getBiome")
    private Holder<Biome> pulseopt$cachedBiome(BlockPos pos, Operation<Holder<Biome>> original) {
        if (!PulseOptConfig.FAST_BIOME_CACHE || pos == null || !(this.noiseBiomeSource instanceof Level)) {
            return original.call(pos);
        }
        long key = pos.asLong();
        Holder<Biome> cached = BiomeLookupCache.get(this.noiseBiomeSource, this.biomeZoomSeed, key);
        if (cached != null) {
            PulseOptStats.BIOMES_CACHED.inc();
            return cached;
        }
        Holder<Biome> computed = original.call(pos);
        BiomeLookupCache.put(this.noiseBiomeSource, this.biomeZoomSeed, key, computed);
        return computed;
    }
}
