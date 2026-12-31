package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha, Client + Server):
 * Fast-paths AttributeInstance.calculateValue() when modifierById is empty (90% of entity attributes!),
 * skipping 3x Map.getOrDefault(op, Map.of()).values().iterator() lookups & iterator allocations!
 */
@Mixin(AttributeInstance.class)
public abstract class AttributeInstanceMixin {
    @Shadow
    @Final
    private Holder<Attribute> attribute;

    @Shadow
    @Final
    private Map<Identifier, AttributeModifier> modifierById;

    @Shadow
    private double baseValue;

    @WrapMethod(method = "calculateValue")
    private double pulseopt$fastNoModifierCalculateValue(Operation<Double> original) {
        if (PulseOptConfig.FAST_ATTR_LOOKUP && this.modifierById.isEmpty()) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return this.attribute.value().sanitizeValue(this.baseValue);
        }
        return original.call();
    }
}
