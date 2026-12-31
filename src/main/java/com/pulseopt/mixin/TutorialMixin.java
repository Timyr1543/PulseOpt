package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.tutorial.Tutorial;
import net.minecraft.client.tutorial.TutorialStepInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Tutorial.class)
public abstract class TutorialMixin {
    @Shadow
    private TutorialStepInstance instance;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipIdleTutorialTick(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.skipIdleTutorialTicks && this.instance == null) {
            PulseOptStats.AMBIENT_TUTORIAL_SKIPPED.incrementAndGet();
            ci.cancel();
        }
    }
}
