package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE LOD / 0-VOLATILE (0.3.0-alpha):
 * Strips the expensive 2nd enchantment-glint pass and 3rd armor-trim pass on DISTANT entities' armor
 * using FrameThresholds (ZERO volatile reads, ZERO Math.max, ZERO dmul per armor piece!).
 */
@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {

    @WrapOperation(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;hasFoil()Z"
            )
    )
    private boolean pulseopt$cullDistantArmorGlint(
            ItemStack stack,
            Operation<Boolean> original,
            @Local(argsOnly = true) Object state
    ) {
        if (FrameThresholds.enabled) {
            if (FrameThresholds.disableEnchantmentGlint) {
                PulseOptStats.ARMOR_GLINT_TRIM_SAVED.inc();
                return false;
            }
            if (FrameThresholds.cullDistantArmorGlintTrim && state instanceof EntityRenderState ers
                    && ers.distanceToCameraSq > 1.0
                    && (FrameThresholds.armorGlintCullAll || ers.distanceToCameraSq > FrameThresholds.armorGlintDistSq)) {
                PulseOptStats.ARMOR_GLINT_TRIM_SAVED.inc();
                return false;
            }
        }
        return original.call(stack);
    }

    @WrapOperation(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"
            )
    )
    private Object pulseopt$cullDistantArmorTrim(
            ItemStack stack,
            DataComponentType<?> componentType,
            Operation<Object> original,
            @Local(argsOnly = true) Object state
    ) {
        if (componentType == DataComponents.TRIM
                && FrameThresholds.enabled && FrameThresholds.cullDistantArmorGlintTrim
                && state instanceof EntityRenderState ers && ers.distanceToCameraSq > 1.0
                && (FrameThresholds.armorGlintCullAll || ers.distanceToCameraSq > FrameThresholds.armorGlintDistSq)) {
            PulseOptStats.ARMOR_GLINT_TRIM_SAVED.inc();
            return null;
        }
        return original.call(stack, componentType);
    }
}
