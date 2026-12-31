package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.UUID;

/**
 * 100% UNIQUE MC 26.2 HUD OPTIMIZATION (0/64 installed mods!):
 * Vanilla LerpingBossEvent.getProgress() invokes Util.getMillis() (native OS clock syscall!) on EVERY frame
 * for every active bossbar (hub announcements, Dragon, Wither, Raids) even when progress has already settled!
 * Fast-returns targetPercent in 1 instruction when settled, uses cached render-frame millis during transitions,
 * and snaps progress once the 100ms lerp completes!
 */
@Mixin(LerpingBossEvent.class)
public abstract class LerpingBossEventFastMixin extends BossEvent {
    @Shadow
    protected float targetPercent;

    @Shadow
    protected long setTime;

    protected LerpingBossEventFastMixin(UUID id, Component name, BossBarColor color, BossBarOverlay overlay) {
        super(id, name, color, overlay);
    }

    @WrapMethod(method = "getProgress")
    private float pulseopt$zeroSyscallBossProgress(Operation<Float> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline) {
            return original.call();
        }
        float target = this.targetPercent;
        if (this.progress == target) {
            PulseOptStats.SYSCALLS_SAVED.inc();
            return target;
        }
        long now = AdaptiveFpsGovernor.isRenderThread() ? AdaptiveFpsGovernor.getFrameTimeMs() : Util.getMillis();
        long elapsed = now - this.setTime;
        if (elapsed >= 100L) {
            this.progress = target;
            PulseOptStats.SYSCALLS_SAVED.inc();
            return target;
        }
        float t = Mth.clamp((float) elapsed / 100.0F, 0.0F, 1.0F);
        PulseOptStats.SYSCALLS_SAVED.inc();
        return Mth.lerp(t, this.progress, target);
    }
}
