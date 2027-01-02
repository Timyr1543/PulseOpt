package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FlameFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.LightCoordsUtil;
import org.spongepowered.asm.mixin.Mixin;

/**
 * PURE ENGINE DISTANT FIRE LOD (0.3.0-alpha):
 * For burning entities beyond 12 blocks (distanceToCameraSq > 144.0), replaces the 3-4 stacked
 * overlapping fire billboards with 1 clean full-height billboard quad (-67% fire vertices & overdraw!).
 * Close burning entities (< 12m) use exact vanilla multi-layer fire!
 */
@Mixin(FlameFeatureRenderer.class)
public abstract class FlameFeatureRendererMixin {

    @WrapMethod(method = "prepare")
    private void pulseopt$distantSingleQuadFlame(
            FlameFeatureRenderer.Submit submit,
            VertexConsumer consumer,
            TextureAtlasSprite fire0,
            TextureAtlasSprite fire1,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || FrameThresholds.irisShadersActive || submit == null) {
            original.call(submit, consumer, fire0, fire1);
            return;
        }
        EntityRenderState state = submit.entityRenderState();
        if (state == null || state.distanceToCameraSq <= 144.0) {
            original.call(submit, consumer, fire0, fire1);
            return;
        }

        PoseStack.Pose pose = submit.pose();
        float scale = state.boundingBoxWidth * 1.4F;
        if (scale <= 0.001F) {
            return;
        }
        pose.scale(scale, scale, scale);
        float height = Math.max(1.0F, state.boundingBoxHeight / scale);
        pose.rotate(submit.rotation());
        pose.translate(0.0F, 0.0F, 0.3F - (float) ((int) height) * 0.02F);

        int light = LightCoordsUtil.withBlock(state.lightCoords, 15);
        float u0 = fire0.getU0();
        float v0 = fire0.getV0();
        float u1 = fire0.getU1();
        float v1 = fire0.getV1();
        float topY = Math.min(height, 1.55F);

        consumer.addVertex(pose, -0.5F, 0.0F, 0.0F).setColor(-1).setUv(u0, v1).setUv1(0, 10).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        consumer.addVertex(pose, 0.5F, 0.0F, 0.0F).setColor(-1).setUv(u1, v1).setUv1(0, 10).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        consumer.addVertex(pose, 0.5F, topY, 0.0F).setColor(-1).setUv(u1, v0).setUv1(0, 10).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        consumer.addVertex(pose, -0.5F, topY, 0.0F).setColor(-1).setUv(u0, v0).setUv1(0, 10).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);

        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
