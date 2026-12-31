package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.resources.sounds.UnderwaterAmbientSoundHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UnderwaterAmbientSoundHandler.class)
public abstract class UnderwaterAmbientSoundHandlerMixin {
    @Unique
    private int pulseopt$tick = 0;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleUnderwaterAmbientTick(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.throttleAmbientSounds && ((++this.pulseopt$tick) & 3) != 0) {
            PulseOptStats.AMBIENT_TUTORIAL_SKIPPED.incrementAndGet();
            ci.cancel();
        }
    }
}
