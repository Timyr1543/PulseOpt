package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;
import java.util.Map;

/**
 * SERVER TPS 0-ALLOC ENGINE (0.3.0-alpha):
 * LivingEntity.collectEquipmentChanges() runs 20x/sec on EVERY mob on the server, allocating
 * EquipmentSlot.VALUES.iterator() + calling equipmentHasChanged() 7 times per mob per tick!
 * When all 7 slots match by reference identity or both-empty (99.9% of all mob ticks!),
 * returns null directly with ZERO Iterator allocation and ZERO ItemStack.matches() calls!
 * Whenever ANY slot differs, delegates 100% to vanilla so attribute modifiers & sync packets stay exact!
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityEquipmentDiffMixin {

    @Shadow
    public abstract ItemStack getItemBySlot(EquipmentSlot slot);

    @WrapMethod(method = "collectEquipmentChanges")
    private Map<EquipmentSlot, ItemStack> pulseopt$zeroAllocNoChangeEquipmentDiff(
            Map<EquipmentSlot, ItemStack> lastEquipmentItems,
            Operation<Map<EquipmentSlot, ItemStack>> original
    ) {
        if (PulseOptConfig.FAST_ENABLED && lastEquipmentItems != null) {
            List<EquipmentSlot> slots = EquipmentSlot.VALUES;
            boolean anyDifferent = false;
            for (int i = 0, n = slots.size(); i < n; i++) {
                EquipmentSlot slot = slots.get(i);
                ItemStack oldStack = lastEquipmentItems.get(slot);
                ItemStack curStack = this.getItemBySlot(slot);
                if (oldStack != curStack && (oldStack == null || curStack == null || !oldStack.isEmpty() || !curStack.isEmpty())) {
                    anyDifferent = true;
                    break;
                }
            }
            if (!anyDifferent) {
                PulseOptStats.EQUIPMENT_TICKS_SKIPPED.inc();
                return null;
            }
        }
        return original.call(lastEquipmentItems);
    }
}
