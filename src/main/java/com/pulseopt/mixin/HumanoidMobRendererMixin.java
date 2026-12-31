package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * PURE ENGINE 0-COPY / 0-VOLATILE & DISTANT ARMOR EXTRACTION SKIP (0.3.0-alpha):
 * Uses @WrapMethod + FrameThresholds to skip DataComponents.EQUIPPABLE on empty armor slots (0% loss!)
 * and skip deep ItemStack.copy() x4 on distant non-invisible entities beyond armorLayerMaxDistance!
 */
@Mixin(HumanoidMobRenderer.class)
public abstract class HumanoidMobRendererMixin {

    @WrapMethod(method = "getEquipmentIfRenderable")
    private static ItemStack pulseopt$fastArmorEquipmentExtract(
            LivingEntity entity,
            EquipmentSlot slot,
            Operation<ItemStack> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastDistantEquipmentExtract
                || entity == null || slot == null) {
            return original.call(entity, slot);
        }

        ItemStack stack = entity.getItemBySlot(slot);
        if (stack.isEmpty()) {
            PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
            return ItemStack.EMPTY;
        }

        if (FrameThresholds.distantLayerCulling && AdaptiveFpsGovernor.hasCamera()
                && !(entity instanceof LocalPlayer)
                && !entity.isInvisible()
                && !(entity instanceof ArmorStand)) {
            double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.armorLayerDistSq) {
                PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
                return ItemStack.EMPTY;
            }
        }
        return original.call(entity, slot);
    }
}
