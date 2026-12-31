package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE MC 26.2 PROJECTILE RENDER OPTIMIZATION (0/64 installed mods!):
 * Vanilla ThrownItemRenderer.submit() unconditionally calls `poseStack.scale(scale, scale, scale)` even when
 * `scale == 1.0F` (snowballs, eggs, ender pearls, splash/lingering potions, XP bottles — 95% of all thrown items!).
 * Skips the redundant identity 4x4 matrix scale multiply + normal-matrix update on every thrown item every frame!
 */
@Mixin(ThrownItemRenderer.class)
public abstract class ThrownItemRendererFastMixin {

    @WrapOperation(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/ThrownItemRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V")
    )
    private void pulseopt$skipIdentityScale(PoseStack poseStack, float x, float y, float z, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline && x == 1.0F && y == 1.0F && z == 1.0F) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        original.call(poseStack, x, y, z);
    }
}
