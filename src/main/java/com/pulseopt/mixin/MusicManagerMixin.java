package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE (v10.0 ZENITH):
 * Skips MusicManager.tick() and its per-tick Minecraft.getSituationalMusic() biome/dimension scan
 * when Minecraft music volume is muted (<= 0.001) and no track is currently playing!
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private SoundInstance currentMusic;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipMutedMusicTick(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.skipIdleToastMusicTicks
                && this.currentMusic == null
                && this.minecraft != null
                && this.minecraft.getMusicVolume() <= 0.001f) {
            PulseOptStats.IDLE_UI_MUSIC_SKIPPED.inc();
            ci.cancel();
        }
    }
}
