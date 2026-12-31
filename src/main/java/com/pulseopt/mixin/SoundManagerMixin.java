package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.SoundDedupeCache;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void pulseopt$optimizePlay(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.soundOptimization || sound == null) {
            return;
        }

        // Never interfere with UI, music, records, master, or looping sounds
        SoundSource source = sound.getSource();
        if (source == SoundSource.UI || source == SoundSource.MUSIC
                || source == SoundSource.RECORDS || source == SoundSource.MASTER
                || sound.isLooping()) {
            return;
        }

        // AbstractSoundInstance.getVolume() requires sound.getSound() to be resolved (non-null)
        Sound resolved = sound.getSound();

        if (resolved != null && cfg.cullSilentSounds && !sound.canStartSilent()) {
            float volume = sound.getVolume();
            if (volume <= 0.001f) {
                PulseOptStats.SOUNDS_CULLED.incrementAndGet();
                cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
                return;
            }
        }

        if (sound.isRelative()) {
            return;
        }

        // BUGFIX #8: Use thread-safe cached camera coordinates (safe even when called off-thread by AsyncParticles!)
        if (cfg.cullDistantSounds && sound.getAttenuation() == SoundInstance.Attenuation.LINEAR
                && AdaptiveFpsGovernor.hasCamera()) {
            double dx = sound.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = sound.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = sound.getZ() - AdaptiveFpsGovernor.getCamZ();
            double distSq = dx * dx + dy * dy + dz * dz;

            double maxRange = (resolved != null)
                    ? Math.max(16.0, sound.getVolume() * 16.0) * 1.15
                    : 64.0;
            if (distSq > maxRange * maxRange) {
                PulseOptStats.SOUNDS_CULLED.incrementAndGet();
                cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
                return;
            }
        }

        int windowMs = cfg.soundDedupeWindowMs;
        if (windowMs > 0) {
            Identifier id = sound.getIdentifier();
            if (id != null) {
                double cellSize = Math.max(0.5, cfg.soundDedupeRadiusBlocks);
                int gx = (int) Math.floor(sound.getX() / cellSize);
                int gy = (int) Math.floor(sound.getY() / cellSize);
                int gz = (int) Math.floor(sound.getZ() / cellSize);

                long key = id.hashCode();
                key = key * 31L + gx;
                key = key * 31L + gy;
                key = key * 31L + gz;

                if (SoundDedupeCache.shouldDedupe(key, windowMs)) {
                    PulseOptStats.SOUNDS_CULLED.incrementAndGet();
                    cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
                }
            }
        }
    }
}
