package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ShadowFeatureRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC SCALAR SHADOW VERTICES (0.3.0-alpha):
 * Vanilla ShadowFeatureRenderer.shadowVertex() allocates 4x new Vector3f() per shadow piece
 * (16-36 heap objects per shadowed entity every frame!) plus an Iterator and 8 fdiv per piece.
 * This mixin transforms shadow quads in pure scalar registers (ZERO Vector3f, ZERO Iterator,
 * 8 fdiv -> 1 fdiv + 4 fmul, and skips invisible pieces with alpha <= 0.01f)!
 */
@Mixin(ShadowFeatureRenderer.class)
public abstract class ShadowFeatureRendererMixin {

    @WrapMethod(method = "prepare")
    private void pulseopt$zeroAllocShadowPrepare(
            ShadowFeatureRenderer.Submit submit,
            VertexConsumer consumer,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline || submit == null || consumer == null) {
            original.call(submit, consumer);
            return;
        }
        List<EntityRenderState.ShadowPiece> pieces = submit.pieces();
        int count = pieces.size();
        if (count == 0) {
            return;
        }

        Matrix4fc m = submit.pose();
        float m00 = m.m00(), m10 = m.m10(), m20 = m.m20(), m30 = m.m30();
        float m01 = m.m01(), m11 = m.m11(), m21 = m.m21(), m31 = m.m31();
        float m02 = m.m02(), m12 = m.m12(), m22 = m.m22(), m32 = m.m32();
        float inv2Radius = -0.5F / submit.radius();
        int noOverlay = OverlayTexture.NO_OVERLAY;

        for (int i = 0; i < count; i++) {
            EntityRenderState.ShadowPiece piece = pieces.get(i);
            float alpha = piece.alpha();
            if (alpha <= 0.01F) {
                continue;
            }
            AABB box = piece.shapeBelow().bounds();
            float rx = piece.relativeX();
            float ry = piece.relativeY();
            float rz = piece.relativeZ();

            float x0 = rx + (float) box.minX;
            float x1 = rx + (float) box.maxX;
            float y = ry + (float) box.minY;
            float z0 = rz + (float) box.minZ;
            float z1 = rz + (float) box.maxZ;

            float u0 = x0 * inv2Radius + 0.5F;
            float u1 = x1 * inv2Radius + 0.5F;
            float v0 = z0 * inv2Radius + 0.5F;
            float v1 = z1 * inv2Radius + 0.5F;
            int color = ARGB.white(alpha);

            float y10 = m10 * y + m30;
            float y11 = m11 * y + m31;
            float y12 = m12 * y + m32;

            consumer.addVertex(m00 * x0 + m20 * z0 + y10, m01 * x0 + m21 * z0 + y11, m02 * x0 + m22 * z0 + y12,
                    color, u0, v0, noOverlay, 15728880, 0.0F, 1.0F, 0.0F);
            consumer.addVertex(m00 * x0 + m20 * z1 + y10, m01 * x0 + m21 * z1 + y11, m02 * x0 + m22 * z1 + y12,
                    color, u0, v1, noOverlay, 15728880, 0.0F, 1.0F, 0.0F);
            consumer.addVertex(m00 * x1 + m20 * z1 + y10, m01 * x1 + m21 * z1 + y11, m02 * x1 + m22 * z1 + y12,
                    color, u1, v1, noOverlay, 15728880, 0.0F, 1.0F, 0.0F);
            consumer.addVertex(m00 * x1 + m20 * z0 + y10, m01 * x1 + m21 * z0 + y11, m02 * x1 + m22 * z0 + y12,
                    color, u1, v0, noOverlay, 15728880, 0.0F, 1.0F, 0.0F);
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
