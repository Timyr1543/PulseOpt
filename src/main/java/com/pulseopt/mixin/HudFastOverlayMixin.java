package com.pulseopt.mixin;

import com.google.common.collect.Ordering;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * PURE ENGINE 0-ALLOC HUD OVERLAYS (0.3.0-alpha):
 * 1. Eliminates EquipmentSlot.values() array allocation on EVERY frame inside Hud.extractCameraOverlays()!
 * 2. Eliminates Ordering.sortedCopy() array + ArrayList + TimSort on every frame in Hud.extractEffects()
 *    when only 1 potion effect is active (Night Vision / Speed / Haste)!
 */
@Mixin(Hud.class)
public abstract class HudFastOverlayMixin {
    @Unique
    private static final EquipmentSlot[] PULSEOPT_EQUIPMENT_SLOTS = EquipmentSlot.values();

    @Unique
    private final ArrayList<Object> pulseopt$singleEffectList = new ArrayList<>(1);

    @WrapOperation(
            method = "extractCameraOverlays",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/EquipmentSlot;values()[Lnet/minecraft/world/entity/EquipmentSlot;"
            )
    )
    private EquipmentSlot[] pulseopt$zeroAllocEquipmentSlots(Operation<EquipmentSlot[]> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return PULSEOPT_EQUIPMENT_SLOTS;
        }
        return original.call();
    }

    @WrapOperation(
            method = "extractEffects",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;"
            )
    )
    @SuppressWarnings({"unchecked", "rawtypes"})
    private <E> List<E> pulseopt$zeroAllocSingleEffectSort(
            Ordering ordering,
            Iterable<E> elements,
            Operation<List<E>> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && elements instanceof Collection<E> col && col.size() == 1) {
            this.pulseopt$singleEffectList.clear();
            this.pulseopt$singleEffectList.add(col.iterator().next());
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return (List<E>) this.pulseopt$singleEffectList;
        }
        return original.call(ordering, elements);
    }
}
