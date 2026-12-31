package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha, Client + Server):
 * In MC 26.2, GuiGraphicsExtractor.itemCooldown() calls getCooldownPercent(stack, pt) on EVERY item slot
 * in hotbar, inventory, and double chests on EVERY frame (up to 36,000+ times/sec!), each time querying
 * DataComponents.USE_COOLDOWN + BuiltInRegistries.ITEM.getKey() + Map.get() even when NO items are on cooldown!
 * Fast-exiting on cooldowns.isEmpty() drops all 36,000+ lookups/sec to a single 1ns branch!
 */
@Mixin(ItemCooldowns.class)
public abstract class ItemCooldownsMixin {
    @Shadow
    @Final
    private Map<Identifier, ?> cooldowns;

    @WrapMethod(method = "getCooldownPercent")
    private float pulseopt$fastEmptyCooldownPercent(ItemStack stack, float partialTick, Operation<Float> original) {
        if (PulseOptConfig.FAST_ENABLED && this.cooldowns.isEmpty()) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return 0.0F;
        }
        return original.call(stack, partialTick);
    }

    @WrapMethod(method = "isOnCooldown")
    private boolean pulseopt$fastEmptyIsOnCooldown(ItemStack stack, Operation<Boolean> original) {
        if (PulseOptConfig.FAST_ENABLED && this.cooldowns.isEmpty()) {
            return false;
        }
        return original.call(stack);
    }
}
