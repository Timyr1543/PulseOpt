package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 100% UNIQUE EntityRenderer optimizations (0 overlaps with ZakoOpt, ApexBoost, Sodium, EntityCulling & EMF!):
 * 1. Distant nametag culling (shouldShowName).
 * 2. Distant fire overlay culling (extractRenderState TAIL).
 * 3. Zero-alloc empty submitNameDisplay() fast-exit (skips pose push/pop when entity has no nametag or score).
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {

    @WrapMethod(method = "shouldShowName")
    private boolean pulseopt$cullDistantNametags(T entity, double distanceToCameraSq, Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.nametagCulling
                && distanceToCameraSq > FrameThresholds.nametagDistSq) {
            PulseOptStats.NAMETAGS_CULLED.inc();
            return false;
        }
        return original.call(entity, distanceToCameraSq);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void pulseopt$cullDistantFireOverlay(T entity, S renderState, float partialTick, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantFire
                || renderState == null || !renderState.displayFireAnimation) {
            return;
        }
        if (FrameThresholds.fireCullAll || renderState.distanceToCameraSq > FrameThresholds.fireDistSq) {
            renderState.displayFireAnimation = false;
            PulseOptStats.FIRE_OVERLAYS_CULLED.inc();
        }
    }

    @Inject(
            method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipEmptyNameDisplayPushPop(
            S renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState,
            int yOffset,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && (renderState == null || (renderState.nameTag == null && renderState.scoreText == null))) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            ci.cancel();
        }
    }
}
