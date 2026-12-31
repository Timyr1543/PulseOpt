package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE GLOBAL-SETTINGS UBO DELTA-SKIP & CACHED SLICE (0.3.0-alpha):
 * 1. Skips redundant MemoryStack + Std140Builder + CommandEncoder.writeToBuffer (glBufferSubData!)
 *    whenever all GlobalSettingsUniform fields are bit-for-bit identical to the previous frame (menus, pause, static frames).
 * 2. Caches GpuBuffer.slice() to eliminate per-frame GpuBufferSlice heap allocation on every update.
 */
@Mixin(GlobalSettingsUniform.class)
public abstract class GlobalSettingsUniformFastMixin {
    @Shadow
    @Final
    private GpuBuffer buffer;

    @Unique
    private GpuBufferSlice pulseopt$cachedSlice;
    @Unique
    private boolean pulseopt$valid = false;
    @Unique
    private int pulseopt$lastW, pulseopt$lastH, pulseopt$lastBlur, pulseopt$lastFx, pulseopt$lastFy, pulseopt$lastFz;
    @Unique
    private float pulseopt$lastGlint, pulseopt$lastTime, pulseopt$lastDx, pulseopt$lastDy, pulseopt$lastDz;
    @Unique
    private boolean pulseopt$lastRgss;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipUnchangedGlobalSettings(
            int width,
            int height,
            double glintStrength,
            long gameTime,
            DeltaTracker deltaTracker,
            int menuBlur,
            Vec3 camPos,
            boolean rgss,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGlPipeline || camPos == null || deltaTracker == null) {
            this.pulseopt$valid = false;
            return;
        }
        int fx = Mth.floor(camPos.x);
        int fy = Mth.floor(camPos.y);
        int fz = Mth.floor(camPos.z);
        float dx = (float) (fx - camPos.x);
        float dy = (float) (fy - camPos.y);
        float dz = (float) (fz - camPos.z);
        float glint = (float) glintStrength;
        float time = ((float) (gameTime % 24000L) + deltaTracker.getGameTimeDeltaPartialTick(false)) / 24000.0F;

        if (this.pulseopt$valid
                && this.pulseopt$lastW == width
                && this.pulseopt$lastH == height
                && this.pulseopt$lastBlur == menuBlur
                && this.pulseopt$lastRgss == rgss
                && this.pulseopt$lastFx == fx
                && this.pulseopt$lastFy == fy
                && this.pulseopt$lastFz == fz
                && Float.floatToRawIntBits(this.pulseopt$lastGlint) == Float.floatToRawIntBits(glint)
                && Float.floatToRawIntBits(this.pulseopt$lastTime) == Float.floatToRawIntBits(time)
                && Float.floatToRawIntBits(this.pulseopt$lastDx) == Float.floatToRawIntBits(dx)
                && Float.floatToRawIntBits(this.pulseopt$lastDy) == Float.floatToRawIntBits(dy)
                && Float.floatToRawIntBits(this.pulseopt$lastDz) == Float.floatToRawIntBits(dz)) {
            RenderSystem.setGlobalSettingsUniform(this.buffer);
            PulseOptStats.GL_CALLS_SAVED.inc();
            ci.cancel();
            return;
        }

        this.pulseopt$lastW = width;
        this.pulseopt$lastH = height;
        this.pulseopt$lastBlur = menuBlur;
        this.pulseopt$lastRgss = rgss;
        this.pulseopt$lastFx = fx;
        this.pulseopt$lastFy = fy;
        this.pulseopt$lastFz = fz;
        this.pulseopt$lastGlint = glint;
        this.pulseopt$lastTime = time;
        this.pulseopt$lastDx = dx;
        this.pulseopt$lastDy = dy;
        this.pulseopt$lastDz = dz;
        this.pulseopt$valid = true;
    }

    @WrapOperation(
            method = "update",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/GpuBuffer;slice()Lcom/mojang/blaze3d/buffers/GpuBufferSlice;")
    )
    private GpuBufferSlice pulseopt$reuseCachedSlice(GpuBuffer buf, Operation<GpuBufferSlice> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGlPipeline && buf == this.buffer) {
            GpuBufferSlice cached = this.pulseopt$cachedSlice;
            if (cached == null) {
                cached = original.call(buf);
                this.pulseopt$cachedSlice = cached;
            }
            return cached;
        }
        return original.call(buf);
    }
}
