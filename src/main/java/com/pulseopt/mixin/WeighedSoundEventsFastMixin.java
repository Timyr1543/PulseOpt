package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.client.sounds.Weighted;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 SOUND EVENT SELECTION OPTIMIZATION (0/64 installed mods!):
 * Vanilla WeighedSoundEvents.getSound() allocates TWO List.iterator() instances per sound played
 * (one in getWeight() to sum all weights, another in getSound() to walk them again!).
 * Caches total weight for flat sound events (invalidated on addSound), adds a 1-element fast-path,
 * and replaces both iterators with zero-allocation indexed loops!
 */
@Mixin(WeighedSoundEvents.class)
public abstract class WeighedSoundEventsFastMixin {
    @Shadow
    @Final
    private List<Weighted<Sound>> list;

    @Unique
    private int pulseopt$cachedWeight = -1;

    @Inject(method = "addSound", at = @At("TAIL"))
    private void pulseopt$invalidateWeight(Weighted<Sound> sound, CallbackInfo ci) {
        this.pulseopt$cachedWeight = -1;
    }

    @WrapMethod(method = "getWeight")
    private int pulseopt$fastGetWeight(Operation<Integer> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call();
        }
        int cached = this.pulseopt$cachedWeight;
        if (cached >= 0) {
            return cached;
        }
        List<Weighted<Sound>> sounds = this.list;
        int total = 0;
        boolean cacheable = true;
        for (int i = 0, n = sounds.size(); i < n; i++) {
            Weighted<Sound> entry = sounds.get(i);
            if (entry instanceof WeighedSoundEvents) {
                cacheable = false;
            }
            total += entry.getWeight();
        }
        if (cacheable) {
            this.pulseopt$cachedWeight = total;
        }
        return total;
    }

    @WrapMethod(method = "getSound(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/client/resources/sounds/Sound;")
    private Sound pulseopt$zeroAllocGetSound(RandomSource random, Operation<Sound> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(random);
        }
        List<Weighted<Sound>> sounds = this.list;
        int n = sounds.size();
        if (n == 0) {
            return SoundManager.EMPTY_SOUND;
        }
        int totalWeight = ((WeighedSoundEvents) (Object) this).getWeight();
        if (totalWeight == 0) {
            return SoundManager.EMPTY_SOUND;
        }
        if (n == 1) {
            // Preserve RNG progression identical to vanilla random.nextInt(totalWeight)
            random.nextInt(totalWeight);
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return sounds.get(0).getSound(random);
        }
        int roll = random.nextInt(totalWeight);
        for (int i = 0; i < n; i++) {
            Weighted<Sound> entry = sounds.get(i);
            roll -= entry.getWeight();
            if (roll < 0) {
                PulseOptStats.ATTR_ALLOCS_SAVED.inc();
                return entry.getSound(random);
            }
        }
        return SoundManager.EMPTY_SOUND;
    }
}
