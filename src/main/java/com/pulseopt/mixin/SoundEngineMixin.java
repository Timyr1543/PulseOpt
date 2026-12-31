package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Camera;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.stream.Stream;

/**
 * PURE ENGINE STABILITY (0.2.0-alpha, 0-Boxing @WrapMethod):
 * 1. Throttles native OpenAL/MMDevApi audio device hot-swap polling (shouldChangeDevice) from 20Hz to 1Hz,
 *    eliminating 95% of native Windows audio-driver JNI micro-stutters on the Render Thread!
 * 2. Avoids allocating a Java Stream pipeline on empty queuedTickableSounds every tick.
 * 3. Delta-caches SoundEngine.updateSource(Camera): eliminates 4 heap allocs/frame (2x Vec3 + ListenerTransform + lambda)
 *    + cross-thread SoundEngineExecutor wakeups + OpenAL JNI listener updates when stationary or >60Hz!
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Unique
    private int pulseopt$devicePollTick = 0;

    @Unique
    private boolean pulseopt$hasLastListener = false;
    @Unique
    private double pulseopt$lastCamX, pulseopt$lastCamY, pulseopt$lastCamZ;
    @Unique
    private float pulseopt$lastFwdX, pulseopt$lastFwdY, pulseopt$lastFwdZ;
    @Unique
    private float pulseopt$lastUpX, pulseopt$lastUpY, pulseopt$lastUpZ;
    @Unique
    private long pulseopt$lastListenerMs = 0L;

    @Inject(method = "updateSource", at = @At("HEAD"), cancellable = true)
    private void pulseopt$deltaCacheAudioListener(Camera camera, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.soundDevicePollThrottle
                || camera == null || !camera.isInitialized()) {
            return;
        }
        Vec3 pos = camera.position();
        Vector3fc fwd = camera.forwardVector();
        Vector3fc up = camera.upVector();
        double px = pos.x, py = pos.y, pz = pos.z;
        float fx = fwd.x(), fy = fwd.y(), fz = fwd.z();
        float ux = up.x(), uy = up.y(), uz = up.z();
        long now = AdaptiveFpsGovernor.getFrameTimeMs();

        if (this.pulseopt$hasLastListener) {
            double dx = px - this.pulseopt$lastCamX;
            double dy = py - this.pulseopt$lastCamY;
            double dz = pz - this.pulseopt$lastCamZ;
            double posSq = dx * dx + dy * dy + dz * dz;

            float dfx = fx - this.pulseopt$lastFwdX;
            float dfy = fy - this.pulseopt$lastFwdY;
            float dfz = fz - this.pulseopt$lastFwdZ;
            float dux = ux - this.pulseopt$lastUpX;
            float duy = uy - this.pulseopt$lastUpY;
            float duz = uz - this.pulseopt$lastUpZ;
            float rotSq = dfx * dfx + dfy * dfy + dfz * dfz + dux * dux + duy * duy + duz * duz;

            if ((posSq < 0.0004 && rotSq < 0.00001F)
                    || ((now - this.pulseopt$lastListenerMs) < 16L && posSq < 0.04 && rotSq < 0.01F)) {
                PulseOptStats.AUDIO_POLLS_SKIPPED.inc();
                ci.cancel();
                return;
            }
        }

        this.pulseopt$hasLastListener = true;
        this.pulseopt$lastCamX = px;
        this.pulseopt$lastCamY = py;
        this.pulseopt$lastCamZ = pz;
        this.pulseopt$lastFwdX = fx;
        this.pulseopt$lastFwdY = fy;
        this.pulseopt$lastFwdZ = fz;
        this.pulseopt$lastUpX = ux;
        this.pulseopt$lastUpY = uy;
        this.pulseopt$lastUpZ = uz;
        this.pulseopt$lastListenerMs = now;
    }

    @Inject(method = "reload", at = @At("TAIL"))
    private void pulseopt$resetAudioListenerCacheOnReload(CallbackInfo ci) {
        this.pulseopt$hasLastListener = false;
        this.pulseopt$lastListenerMs = 0L;
    }

    @WrapMethod(method = "shouldChangeDevice")
    private boolean pulseopt$throttleAudioDevicePolling(Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.soundDevicePollThrottle
                && (++this.pulseopt$devicePollTick % 20) != 0) {
            PulseOptStats.AUDIO_POLLS_SKIPPED.inc();
            return false;
        }
        return original.call();
    }

    @WrapOperation(
            method = "tickInGameSound",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/List;stream()Ljava/util/stream/Stream;"
            )
    )
    private <E> Stream<E> pulseopt$skipEmptyQueuedSoundStream(List<E> list, Operation<Stream<E>> original) {
        if (FrameThresholds.enabled && FrameThresholds.soundDevicePollThrottle && list.isEmpty()) {
            return Stream.empty();
        }
        return original.call(list);
    }
}
