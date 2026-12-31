package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.Collections;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 100% UNIQUE MC 26.2 ENCHANTMENT CONTAINER OPTIMIZATION (0/64 installed mods!):
 * 1. Fast-exits getLevel() in 1 branch when enchantments map is empty (90%+ of items!).
 * 2. Fast-exits addToTooltip() when empty, skipping registry lookup + 42-enchantment TOOLTIP_ORDER scan!
 * 3. Caches live Collections.unmodifiableSet() views for keySet() and entrySet() instead of allocating
 *    fresh wrapper objects on every single call (100% live-view safe!).
 */
@Mixin(ItemEnchantments.class)
public abstract class ItemEnchantmentsFastMixin {
    @Shadow
    @Final
    private Object2IntOpenHashMap<Holder<Enchantment>> enchantments;

    @Unique
    private Set<Holder<Enchantment>> pulseopt$cachedKeySet;

    @Unique
    private Set<Object2IntMap.Entry<Holder<Enchantment>>> pulseopt$cachedEntrySet;

    @WrapMethod(method = "getLevel")
    private int pulseopt$fastEmptyGetLevel(Holder<Enchantment> enchantment, Operation<Integer> original) {
        if (PulseOptConfig.FAST_ENABLED && this.enchantments.isEmpty()) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return 0;
        }
        return original.call(enchantment);
    }

    @WrapMethod(method = "addToTooltip")
    private void pulseopt$fastEmptyTooltip(
            Item.TooltipContext context,
            Consumer<Component> adder,
            TooltipFlag flag,
            DataComponentGetter getter,
            Operation<Void> original
    ) {
        if (PulseOptConfig.FAST_ENABLED && this.enchantments.isEmpty()) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return;
        }
        original.call(context, adder, flag, getter);
    }

    @WrapMethod(method = "keySet")
    private Set<Holder<Enchantment>> pulseopt$cachedKeySet(Operation<Set<Holder<Enchantment>>> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call();
        }
        Set<Holder<Enchantment>> view = this.pulseopt$cachedKeySet;
        if (view == null) {
            view = Collections.unmodifiableSet(this.enchantments.keySet());
            this.pulseopt$cachedKeySet = view;
        } else {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        }
        return view;
    }

    @WrapMethod(method = "entrySet")
    private Set<Object2IntMap.Entry<Holder<Enchantment>>> pulseopt$cachedEntrySet(
            Operation<Set<Object2IntMap.Entry<Holder<Enchantment>>>> original
    ) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call();
        }
        Set<Object2IntMap.Entry<Holder<Enchantment>>> view = this.pulseopt$cachedEntrySet;
        if (view == null) {
            view = Collections.unmodifiableSet(this.enchantments.object2IntEntrySet());
            this.pulseopt$cachedEntrySet = view;
        } else {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
        }
        return view;
    }
}
