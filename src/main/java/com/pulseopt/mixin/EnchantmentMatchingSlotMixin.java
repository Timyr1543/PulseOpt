package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * Replaces Enchantment.matchingSlot(EquipmentSlot)'s per-call List.stream().anyMatch(Predicate)
 * with a lazy-computed bitmask (1 CPU cycle, ZERO Stream, ZERO lambda allocations!).
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentMatchingSlotMixin {
    @Shadow
    @Final
    private Enchantment.EnchantmentDefinition definition;

    @Unique
    private int pulseopt$slotMask = -1;

    @WrapMethod(method = "matchingSlot")
    private boolean pulseopt$bitmaskMatchingSlot(EquipmentSlot slot, Operation<Boolean> original) {
        if (!PulseOptConfig.FAST_ENABLED || slot == null) {
            return original.call(slot);
        }
        int mask = this.pulseopt$slotMask;
        if (mask < 0) {
            int computed = 0;
            List<EquipmentSlotGroup> groups = this.definition.slots();
            List<EquipmentSlot> allSlots = EquipmentSlot.VALUES;
            for (int i = 0, n = allSlots.size(); i < n; i++) {
                EquipmentSlot s = allSlots.get(i);
                for (int g = 0, gn = groups.size(); g < gn; g++) {
                    if (groups.get(g).test(s)) {
                        computed |= (1 << s.ordinal());
                        break;
                    }
                }
            }
            this.pulseopt$slotMask = computed;
            mask = computed;
        }
        return (mask & (1 << slot.ordinal())) != 0;
    }
}
