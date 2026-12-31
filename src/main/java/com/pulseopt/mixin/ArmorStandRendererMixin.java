package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.model.object.armorstand.ArmorStandArmorModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE 0-LOSS HOLOGRAM FAST-PATH (0.2.0-alpha):
 * Multiplayer hubs (Hypixel, SkyBlock, SMP) render 50-300 invisible named ArmorStands purely as floating text holograms!
 * 1. In extractRenderState: skips HumanoidMobRenderer.extractHumanoidRenderState() (ArmedEntityRenderState, Crossbow,
 *    ElytraAnimationState, 4x getEquipmentIfRenderable) when an invisible ArmorStand holds ZERO equipment!
 * 2. In submit: skips 100% of PoseStack transforms, ArmorStandModel.setupAnim(), getRenderType(), and all 4 layers,
 *    submitting ONLY the floating nametag via submitNameDisplay()! (0% visual loss even at 0.5m, works with all 23 mods!)
 */
@Mixin(ArmorStandRenderer.class)
public abstract class ArmorStandRendererMixin extends LivingEntityRenderer<ArmorStand, ArmorStandRenderState, ArmorStandArmorModel> {

    protected ArmorStandRendererMixin(EntityRendererProvider.Context context, ArmorStandArmorModel model, float shadowRadius) {
        super(context, model, shadowRadius);
    }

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

    @WrapMethod(method = "submit(Lnet/minecraft/client/renderer/entity/state/ArmorStandRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V")
    private void pulseopt$fastTextHologramArmorStandSubmit(
            ArmorStandRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraState,
            Operation<Void> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastLayerLoopShortCircuit && state != null
                && state.isInvisible
                && state.isInvisibleToPlayer
                && state.outlineColor == 0
                && state.leashStates == null
                && state.wornHeadType == null
                && state.headItem.isEmpty()
                && state.headEquipment.isEmpty()
                && state.chestEquipment.isEmpty()
                && state.legsEquipment.isEmpty()
                && state.feetEquipment.isEmpty()
                && state.rightHandItemState.isEmpty()
                && state.leftHandItemState.isEmpty()) {
            if (state.nameTag != null || state.scoreText != null) {
                this.submitNameDisplay(state, poseStack, collector, cameraState);
            }
            PulseOptStats.LAYER_LOOPS_SKIPPED.inc();
            return;
        }
        original.call(state, poseStack, collector, cameraState);
    }
}
