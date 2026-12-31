package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEquipment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE (v9.0 HYPERNOVA):
 * Eliminates pointless client-side EntityEquipment.tick() EnumMap.entrySet().iterator() heap allocations
 * and 6x ItemStack.inventoryTick() calls every tick for remote mobs, players, and ArmorStands!
 * Zero visual loss — item ticking is authoritative on the server and only meaningful for LocalPlayer on client.
 */
@Mixin(EntityEquipment.class)
public abstract class EntityEquipmentMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$skipRemoteClientEquipmentTick(Entity entity, CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.skipClientRemoteEquipmentTick || entity == null) {
            return;
        }
        if (entity.level().isClientSide() && !(entity instanceof LocalPlayer)) {
            PulseOptStats.EQUIPMENT_TICKS_SKIPPED.incrementAndGet();
            ci.cancel();
        }
    }
}
