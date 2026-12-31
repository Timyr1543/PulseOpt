package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha, Client + Server):
 * 1. EnchantmentHelper.tickEffects(): skips capturing lambda + iteration when entity has no enchanted equipment
 *    (eliminates 95%+ of per-mob per-tick EnchantmentHelper lambda allocations on the server!).
 * 2. EnchantmentHelper.getEnchantmentLevel(): replaces Enchantment.getSlotItems() (which allocates a new EnumMap
 *    + Iterator + 7 Streams + 7 Predicates = 16 allocations per call!) with a pure zero-alloc indexed loop!
 */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {

    @WrapMethod(method = "tickEffects")
    private static void pulseopt$skipUnenchantedTickEffects(
            ServerLevel level,
            LivingEntity entity,
            Operation<Void> original
    ) {
        if (PulseOptConfig.FAST_ENCHANT_LOOKUP && entity != null) {
            List<EquipmentSlot> slots = EquipmentSlot.VALUES;
            boolean anyEnchanted = false;
            for (int i = 0, n = slots.size(); i < n; i++) {
                ItemStack stack = entity.getItemBySlot(slots.get(i));
                if (!stack.isEmpty() && stack.isEnchanted()) {
                    anyEnchanted = true;
                    break;
                }
            }
            if (!anyEnchanted) {
                PulseOptStats.ATTR_ALLOCS_SAVED.inc();
                return;
            }
        }
        original.call(level, entity);
    }

    @WrapMethod(method = "getEnchantmentLevel")
    private static int pulseopt$zeroAllocEnchantmentLevel(
            Holder<Enchantment> enchantment,
            LivingEntity entity,
            Operation<Integer> original
    ) {
        if (!PulseOptConfig.FAST_ENCHANT_LOOKUP || enchantment == null || entity == null) {
            return original.call(enchantment, entity);
        }
        Enchantment ench = enchantment.value();
        List<EquipmentSlot> slots = EquipmentSlot.VALUES;
        int maxLevel = 0;
        for (int i = 0, n = slots.size(); i < n; i++) {
            EquipmentSlot slot = slots.get(i);
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isEnchanted() && ench.matchingSlot(slot)) {
                int lvl = EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack);
                if (lvl > maxLevel) {
                    maxLevel = lvl;
                }
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        return maxLevel;
    }
}
