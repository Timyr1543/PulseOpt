package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE LOD / 0-VOLATILE (0.3.0-alpha):
 * 1. Strips the outer 2nd-layer skin cubes on DISTANT hub players via FrameThresholds.
 * 2. 1-branch @WrapMethod short-circuit for AvatarRenderer.shouldRenderLayers(AvatarRenderState).
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL")
    )
    private void pulseopt$simplifyDistantPlayerSecondLayer(
            Avatar avatar,
            AvatarRenderState renderState,
            float partialTick,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantPlayerSecondLayer
                || avatar == null || renderState == null || avatar instanceof LocalPlayer) {
            return;
        }
        double distSq = renderState.distanceToCameraSq;
        double maxDistSq = FrameThresholds.playerSecondLayerDistSq;
        if (distSq > maxDistSq) {
            boolean changed = renderState.showJacket || renderState.showLeftSleeve || renderState.showRightSleeve
                    || renderState.showLeftPants || renderState.showRightPants;
            renderState.showJacket = false;
            renderState.showLeftSleeve = false;
            renderState.showRightSleeve = false;
            renderState.showLeftPants = false;
            renderState.showRightPants = false;

            if (distSq > maxDistSq * 1.8225) {
                changed |= renderState.showHat || renderState.showExtraEars;
                renderState.showHat = false;
                renderState.showExtraEars = false;
            }
            if (changed) {
                PulseOptStats.PLAYER_SKIN_LOD_SAVED.inc();
            }
        }
    }

    @WrapMethod(method = "shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Z")
    private boolean pulseopt$shortCircuitDistantPlayerLayers(
            AvatarRenderState renderState,
            Operation<Boolean> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastLayerLoopShortCircuit
                && FrameThresholds.distantLayerCulling && FrameThresholds.cullExtraLayers
                && renderState != null && !renderState.isInvisible && !renderState.isSpectator
                && renderState.distanceToCameraSq > FrameThresholds.maxLayerDistSq) {
            PulseOptStats.LAYER_LOOPS_SKIPPED.inc();
            return false;
        }
        return original.call(renderState);
    }
}
