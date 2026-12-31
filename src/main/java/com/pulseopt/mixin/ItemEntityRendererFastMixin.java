package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.math.Axis;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 DROPPED ITEM RENDER OPTIMIZATION (0/64 installed mods!):
 * Vanilla ItemEntityRenderer.submit() calls `Axis.YP.rotation(spin)` which allocates a fresh `new Quaternionf()`
 * on EVERY dropped item EVERY frame (PoseStack.mulPose immediately copies its values without retaining it!).
 * Reuses a single per-renderer scratch Quaternionf for zero-allocation dropped-item rotation!
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererFastMixin {
    @Unique
    private final Quaternionf pulseopt$spinQuat = new Quaternionf();

    @WrapOperation(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotation(F)Lorg/joml/Quaternionf;")
    )
    private Quaternionf pulseopt$reuseSpinQuat(Axis axis, float angle, Operation<Quaternionf> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && axis == Axis.YP) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return this.pulseopt$spinQuat.rotationY(angle);
        }
        return original.call(axis, angle);
    }
}
