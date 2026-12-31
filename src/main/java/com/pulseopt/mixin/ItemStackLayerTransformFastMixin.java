package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.ints.IntList;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 ITEM LAYER ENGINE OPTIMIZATION (0/64 installed mods!):
 * 1. Skips PoseStack$Pose.mulPose(this.localTransform) inside LayerRenderState.applyTransform() whenever
 *    localTransform is identity (~99%+ of all Minecraft items — saves 4x4 + 3x3 matrix multiply = 91 FMA ops/item!).
 * 2. Skips redundant Matrix4f.identity() writes inside LayerRenderState.clear() when already identity.
 * 3. Fast-exits empty IntList.toArray(EMPTY_TINTS) virtual calls inside LayerRenderState.submit().
 */
@Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
public abstract class ItemStackLayerTransformFastMixin {

    @WrapOperation(
            method = "applyTransform",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;mulPose(Lorg/joml/Matrix4fc;)V"
            )
    )
    private void pulseopt$skipIdentityLocalTransform(
            PoseStack.Pose pose, Matrix4fc localTransform, Operation<Void> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && localTransform != null && (localTransform.properties() & Matrix4fc.PROPERTY_IDENTITY) != 0) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        original.call(pose, localTransform);
    }

    @WrapOperation(
            method = "clear",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Matrix4f;identity()Lorg/joml/Matrix4f;",
                    remap = false
            )
    )
    private Matrix4f pulseopt$skipAlreadyIdentityClear(Matrix4f mat, Operation<Matrix4f> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && (mat.properties() & Matrix4fc.PROPERTY_IDENTITY) != 0) {
            return mat;
        }
        return original.call(mat);
    }

    @WrapOperation(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lit/unimi/dsi/fastutil/ints/IntList;toArray([I)[I",
                    remap = false
            )
    )
    private int[] pulseopt$fastEmptyTintLayers(IntList tintLayers, int[] empty, Operation<int[]> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && tintLayers.isEmpty()) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return empty;
        }
        return original.call(tintLayers, empty);
    }
}
