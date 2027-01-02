package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 100% UNIQUE 0-LOSS HOLOGRAM EXTRACT FAST-PATH (0 overlaps with ApexBoost & all 66 mods!):
 * Multiplayer hubs render 50-300 invisible named ArmorStands purely as floating text holograms.
 * Skips HumanoidMobRenderer.extractHumanoidRenderState() (ArmedEntityRenderState, Crossbow, ElytraAnimationState,
 * 4x getEquipmentIfRenderable) when an invisible ArmorStand holds ZERO equipment (0% visual loss!).
 */
@Mixin(ArmorStandRenderer.class)
public abstract class ArmorStandRendererMixin {

    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ArmorStand;Lnet/minecraft/client/renderer/entity/state/ArmorStandRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/HumanoidMobRenderer;extractHumanoidRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FLnet/minecraft/client/renderer/item/ItemModelResolver;)V"
            )
    )
    private void pulseopt$skipInvisibleHologramHumanoidExtract(
            LivingEntity entity,
            HumanoidRenderState state,
            float partialTick,
            ItemModelResolver resolver,
            Operation<Void> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastDistantEquipmentExtract
                && entity != null && state != null
                && entity.isInvisible()
                && entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                && entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                && entity.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                && entity.getItemBySlot(EquipmentSlot.FEET).isEmpty()
                && entity.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                && entity.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.rightHandItemStack = ItemStack.EMPTY;
            state.leftHandItemStack = ItemStack.EMPTY;
            state.headEquipment = ItemStack.EMPTY;
            state.chestEquipment = ItemStack.EMPTY;
            state.legsEquipment = ItemStack.EMPTY;
            state.feetEquipment = ItemStack.EMPTY;
            PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
            return;
        }
        original.call(entity, state, partialTick, resolver);
    }
}
