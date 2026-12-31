package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.RemotePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE HUB OPTIMIZER (0.3.0-alpha):
 * Skips RemotePlayer.updateBob() (cape/view bobbing Math.sqrt) for distant or off-screen hub players
 * (where capes are not rendered anyway), preserving 100% of nearby player cape physics!
 */
@Mixin(RemotePlayer.class)
public abstract class RemotePlayerMixin {

    @WrapOperation(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/RemotePlayer;updateBob()V"
            )
    )
    private void pulseopt$skipDistantRemotePlayerBob(RemotePlayer self, Operation<Void> original) {
        if (FrameThresholds.enabled && AdaptiveFpsGovernor.hasCamera()) {
            double dx = self.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = self.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = self.getZ() - AdaptiveFpsGovernor.getCamZ();
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > FrameThresholds.capeLayerDistSq
                    || (distSq > 64.0 && AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 3.0))) {
                PulseOptStats.WALK_ANIM_SKIPPED.inc();
                return;
            }
        }
        original.call(self);
    }
}
