package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha):
 * When Subtitles are enabled and currently empty (quiet moment), skips SoundManager.getListenerTransform(),
 * audibleSubtitles.clear(), and subtitles.iterator() allocations every frame (0% visual loss!).
 */
@Mixin(SubtitleOverlay.class)
public abstract class SubtitleOverlayMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private List<?> subtitles;

    @Shadow
    private boolean isListening;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipIdleSubtitlePass(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (cfg.enabled && cfg.skipIdleToastMusicTicks
                && this.isListening
                && this.subtitles.isEmpty()
                && this.minecraft != null
                && this.minecraft.options != null
                && this.minecraft.options.showSubtitles().get()) {
            PulseOptStats.IDLE_UI_MUSIC_SKIPPED.inc();
            ci.cancel();
        }
    }
}
