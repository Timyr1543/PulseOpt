package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.apache.commons.lang3.function.TriConsumer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * 100% UNIQUE MC 26.2 ITEM ATTRIBUTE OPTIMIZATION (0/64 installed mods!):
 * Replaces List.iterator() allocations and enum switch-map lookups across all 4 hot ItemAttributeModifiers
 * methods (3x forEach + compute) with instant empty fast-paths and zero-alloc indexed loops!
 */
@Mixin(ItemAttributeModifiers.class)
public abstract class ItemAttributeModifiersFastMixin {
    @Shadow
    @Final
    private List<ItemAttributeModifiers.Entry> modifiers;

    @WrapMethod(method = "forEach(Lnet/minecraft/world/entity/EquipmentSlotGroup;Lorg/apache/commons/lang3/function/TriConsumer;)V")
    private void pulseopt$fastForEachGroupTri(
            EquipmentSlotGroup slotGroup,
            TriConsumer<Holder<Attribute>, AttributeModifier, ItemAttributeModifiers.Display> consumer,
            Operation<Void> original
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            original.call(slotGroup, consumer);
            return;
        }
        List<ItemAttributeModifiers.Entry> list = this.modifiers;
        int n = list.size();
        if (n == 0) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return;
        }
        for (int i = 0; i < n; i++) {
            ItemAttributeModifiers.Entry entry = list.get(i);
            if (entry.slot().equals(slotGroup)) {
                consumer.accept(entry.attribute(), entry.modifier(), entry.display());
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
    }

    @WrapMethod(method = "forEach(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V")
    private void pulseopt$fastForEachGroupBi(
            EquipmentSlotGroup slotGroup,
            BiConsumer<Holder<Attribute>, AttributeModifier> consumer,
            Operation<Void> original
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            original.call(slotGroup, consumer);
            return;
        }
        List<ItemAttributeModifiers.Entry> list = this.modifiers;
        int n = list.size();
        if (n == 0) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return;
        }
        for (int i = 0; i < n; i++) {
            ItemAttributeModifiers.Entry entry = list.get(i);
            if (entry.slot().equals(slotGroup)) {
                consumer.accept(entry.attribute(), entry.modifier());
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
    }

    @WrapMethod(method = "forEach(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V")
    private void pulseopt$fastForEachSlotBi(
            EquipmentSlot slot,
            BiConsumer<Holder<Attribute>, AttributeModifier> consumer,
            Operation<Void> original
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            original.call(slot, consumer);
            return;
        }
        List<ItemAttributeModifiers.Entry> list = this.modifiers;
        int n = list.size();
        if (n == 0) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return;
        }
        for (int i = 0; i < n; i++) {
            ItemAttributeModifiers.Entry entry = list.get(i);
            if (entry.slot().test(slot)) {
                consumer.accept(entry.attribute(), entry.modifier());
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
    }

    @WrapMethod(method = "compute")
    private double pulseopt$fastCompute(
            Holder<Attribute> attribute,
            double baseValue,
            EquipmentSlot slot,
            Operation<Double> original
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(attribute, baseValue, slot);
        }
        List<ItemAttributeModifiers.Entry> list = this.modifiers;
        int n = list.size();
        if (n == 0) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return baseValue;
        }
        double result = baseValue;
        for (int i = 0; i < n; i++) {
            ItemAttributeModifiers.Entry entry = list.get(i);
            if (!entry.slot().test(slot) || entry.attribute() != attribute) {
                continue;
            }
            AttributeModifier mod = entry.modifier();
            double amount = mod.amount();
            AttributeModifier.Operation op = mod.operation();
            if (op == AttributeModifier.Operation.ADD_VALUE) {
                result += amount;
            } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                result += amount * baseValue;
            } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                result += amount * result;
            } else {
                return original.call(attribute, baseValue, slot);
            }
        }
        PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        return result;
    }
}
