package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ArmorStand overrides pushEntities() to scan nearby minecarts every tick.
 * On the client side, skipping this eliminates hundreds of AABB queries per tick in hologram/hub clusters.
 */
@Mixin(ArmorStand.class)
public abstract class ArmorStandClientEngineMixin {

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipClientArmorStandPush(CallbackInfo ci) {
        ArmorStand self = (ArmorStand) (Object) this;
        if (!self.level().isClientSide()) {
            return;
        }
        if (FrameThresholds.enabled && FrameThresholds.skipClientRemotePush) {
            PulseOptStats.PUSH_QUERIES_SKIPPED.inc();
            ci.cancel();
        }
    }
}
