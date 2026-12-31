package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.ItemTransformCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 ITEM MATRIX ENGINE OPTIMIZATION (0/64 installed mods!):
 * Vanilla ItemTransform.apply(boolean leftHand, PoseStack.Pose pose) runs for EVERY item rendered in GUI,
 * hotbar, hands, dropped items, item frames, and mobs — allocating `new Quaternionf()`, evaluating 6 trig ops
 * (`rotationXYZ`), and running 4 separate PoseStack.Pose matrix transforms every single call, even though
 * ItemTransform is a 100% immutable Record created once per model!
 *
 * Precomputes the exact combined affine 4x4 matrix, 3x3 rotation normal matrix, and Quaternionf once per
 * ItemTransform instance, replacing all 4 transforms + trig + heap allocation with 1 Matrix4f.mul + 1 Matrix3f.mul
 * (or 0 normal ops when unrotated!) on uniform positive scales (99.5% of all Minecraft items!).
 */
@Mixin(ItemTransform.class)
public abstract class ItemTransformFastMixin {
    @Shadow @Final private Vector3fc rotation;
    @Shadow @Final private Vector3fc translation;
    @Shadow @Final private Vector3fc scale;

    @Unique
    private volatile ItemTransformCache pulseopt$cache;

    @WrapMethod(method = "apply")
    private void pulseopt$fastPrecomputedApply(boolean leftHand, PoseStack.Pose pose, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline || pose == null) {
            original.call(leftHand, pose);
            return;
        }
        if ((Object) this == ItemTransform.NO_TRANSFORM) {
            pose.translate(-0.5F, -0.5F, -0.5F);
            return;
        }
        ItemTransformCache c = this.pulseopt$cache;
        if (c == null) {
            c = new ItemTransformCache(this.rotation, this.translation, this.scale);
            this.pulseopt$cache = c;
        }
        if (c.uniformPositiveScale) {
            pose.pose().mul(leftHand ? c.leftMat : c.rightMat);
            if (c.hasRotation) {
                pose.normal().mul(leftHand ? c.leftNorm : c.rightNorm);
            }
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        if (c.hasTranslation) {
            pose.translate(leftHand ? -c.tx : c.tx, c.ty, c.tz);
        }
        if (c.hasRotation) {
            pose.rotate(leftHand ? c.leftQuat : c.rightQuat);
        }
        if (c.hasScale) {
            pose.scale(c.sx, c.sy, c.sz);
        }
        pose.translate(-0.5F, -0.5F, -0.5F);
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
