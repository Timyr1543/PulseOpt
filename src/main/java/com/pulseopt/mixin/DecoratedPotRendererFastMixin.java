package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.math.Axis;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 DECORATED POT RENDER OPTIMIZATION (0/64 installed mods!):
 * Eliminates per-frame `new Quaternionf()` allocations in DecoratedPotRenderer.submit() wobble rotations
 * by reusing a single per-renderer scratch Quaternionf (PoseStack.rotateAround never retains the quaternion).
 */
@Mixin(DecoratedPotRenderer.class)
public abstract class DecoratedPotRendererFastMixin {
    @Unique
    private final Quaternionf pulseopt$wobbleQuat = new Quaternionf();

    @WrapOperation(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/DecoratedPotRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotation(F)Lorg/joml/Quaternionf;")
    )
    private Quaternionf pulseopt$reuseWobbleQuat(Axis axis, float angle, Operation<Quaternionf> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            if (axis == Axis.XP) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return this.pulseopt$wobbleQuat.rotationX(angle);
            }
            if (axis == Axis.YP) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return this.pulseopt$wobbleQuat.rotationY(angle);
            }
            if (axis == Axis.ZP) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return this.pulseopt$wobbleQuat.rotationZ(angle);
            }
        }
        return original.call(axis, angle);
    }
}
