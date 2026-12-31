package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.XpOrbQuadPool;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ExperienceOrbRenderer;
import net.minecraft.client.renderer.entity.state.ExperienceOrbRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 EXPERIENCE ORB RENDER OPTIMIZATION (0/64 installed mods!):
 * Vanilla ExperienceOrbRenderer.submit() allocates a 7-field capturing lambda (~48B) per XP orb EVERY frame,
 * runs 4 UV divisions/mods, and runs 4 full PoseStack.Pose + normal-matrix transforms per orb!
 * Replaces it with frame-pooled zero-alloc XpOrbQuadPool + precomputed 11-icon UV table + single normal transform!
 */
@Mixin(ExperienceOrbRenderer.class)
public abstract class ExperienceOrbRendererFastMixin extends EntityRenderer<ExperienceOrb, ExperienceOrbRenderState> {
    @Shadow
    @Final
    private static RenderType RENDER_TYPE;

    protected ExperienceOrbRendererFastMixin(EntityRendererProvider.Context context) {
        super(context);
    }

    @WrapMethod(method = "submit(Lnet/minecraft/client/renderer/entity/state/ExperienceOrbRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V")
    private void pulseopt$zeroAllocSubmit(
            ExperienceOrbRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(state, poseStack, collector, camera);
            return;
        }
        float age = state.ageInTicks / 2.0F;
        int r = (int) ((Mth.sin((double) age) + 1.0F) * 0.5F * 255.0F);
        int b = (int) ((Mth.sin((double) (age + 4.1887903F)) + 1.0F) * 0.1F * 255.0F);

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.1F, 0.0F);
        poseStack.mulPose(camera.orientation);
        poseStack.scale(0.3F, 0.3F, 0.3F);
        collector.submitCustomGeometry(poseStack, RENDER_TYPE, XpOrbQuadPool.acquire(r, b, state.icon, state.lightCoords));
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
