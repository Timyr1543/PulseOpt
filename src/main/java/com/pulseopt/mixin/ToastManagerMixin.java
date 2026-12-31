package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Deque;
import java.util.List;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha):
 * Vanilla ToastManager.update() allocates new MutableBoolean(false) + a capturing Predicate lambda
 * on EVERY SINGLE FRAME (900 heap allocations/sec at 450 FPS!) even when zero toasts exist!
 * BUGFIX 0.2.0: Tracks showNowPlayingToast() / hideNowPlayingToast() / clear() lifecycle so idle frames
 * are skipped EVEN WHEN MUSIC VOLUME IS 100% ON (preserving smooth NowPlayingToast slide-in/out)!
 */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
    @Shadow
    @Final
    private List<?> visibleToasts;

    @Shadow
    @Final
    private Deque<Toast> queued;

    @Unique
    private long pulseopt$nowPlayingActiveUntilMs = 0L;

    @Inject(method = "showNowPlayingToast", at = @At("HEAD"))
    private void pulseopt$onShowNowPlaying(CallbackInfo ci) {
        this.pulseopt$nowPlayingActiveUntilMs = AdaptiveFpsGovernor.getFrameTimeMs() + 12_000L;
    }

    @Inject(method = "hideNowPlayingToast", at = @At("HEAD"))
    private void pulseopt$onHideNowPlaying(CallbackInfo ci) {
        long limit = AdaptiveFpsGovernor.getFrameTimeMs() + 1_500L;
        if (this.pulseopt$nowPlayingActiveUntilMs > limit) {
            this.pulseopt$nowPlayingActiveUntilMs = limit;
        }
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void pulseopt$onClearToasts(CallbackInfo ci) {
        this.pulseopt$nowPlayingActiveUntilMs = 0L;
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipIdleToastUpdate(CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.skipIdleToastMusicTicks
                && this.visibleToasts.isEmpty()
                && this.queued.isEmpty()
                && AdaptiveFpsGovernor.getFrameTimeMs() >= this.pulseopt$nowPlayingActiveUntilMs) {
            PulseOptStats.IDLE_UI_MUSIC_SKIPPED.inc();
            ci.cancel();
        }
    }
}
