package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE 0-BOXING / 0-VOLATILE (0.3.0-alpha):
 * 1. Zero-alloc isEntityUpsideDown fast-path for unnamed & plain-text named entities.
 * 2. Fast-path extractNameTags skipping 2 AttributeMap lookups (NAME_TAG_DISTANCE + BELOW_NAME_DISTANCE)
 *    for unnamed, teamless non-Avatar living entities (~95% of mobs!).
 * 3. Master 1-branch @WrapMethod short-circuit for shouldRenderLayers using FrameThresholds.maxLayerDistSq!
 * 4. Pre-extraction empty/distant head-item resolver skip using FrameThresholds.armorLayerDistSq!
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> {

    @WrapMethod(method = "extractNameTags(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V")
    private void pulseopt$fastUnnamedMobNameTags(T entity, S renderState, float partialTick, Operation<Void> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && entity != null && renderState != null
                && !(entity instanceof Avatar)
                && !entity.hasCustomName() && !entity.shouldShowName()
                && entity.getTeam() == null
                && AdaptiveFpsGovernor.hasCamera()) {
            double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
            renderState.distanceToCameraSq = dx * dx + dy * dy + dz * dz;
            renderState.nameTag = null;
            renderState.scoreText = null;
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return;
        }
        original.call(entity, renderState, partialTick);
    }

    @WrapMethod(method = "isEntityUpsideDown")
    private boolean pulseopt$zeroAllocIsUpsideDown(T entity, Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.preparedTextCache && entity != null) {
            Component customName = entity.getCustomName();
            if (customName == null) {
                return false;
            }
            if (customName.getContents() instanceof PlainTextContents pt && customName.getSiblings().isEmpty()) {
                String text = pt.text();
                return "Dinnerbone".equals(text) || "Grumm".equals(text);
            }
        }
        return original.call(entity);
    }

    @WrapMethod(method = "shouldRenderLayers")
    private boolean pulseopt$shortCircuitDistantLayerLoop(S renderState, Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastLayerLoopShortCircuit
                && FrameThresholds.distantLayerCulling && FrameThresholds.cullExtraLayers
                && renderState != null && !renderState.isInvisible
                && renderState.distanceToCameraSq > FrameThresholds.maxLayerDistSq) {
            PulseOptStats.LAYER_LOOPS_SKIPPED.inc();
            return false;
        }
        return original.call(renderState);
    }

    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForLiving(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/LivingEntity;)V"
            )
    )
    private void pulseopt$skipEmptyOrDistantHeadItemResolve(
            ItemModelResolver resolver,
            ItemStackRenderState headState,
            ItemStack stack,
            ItemDisplayContext ctx,
            LivingEntity entity,
            Operation<Void> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastDistantEquipmentExtract) {
            if (stack == null || stack.isEmpty()) {
                headState.clear();
                PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
                return;
            }
            if (FrameThresholds.distantLayerCulling && FrameThresholds.cullExtraLayers
                    && AdaptiveFpsGovernor.hasCamera()
                    && entity != null && !(entity instanceof LocalPlayer)
                    && !entity.isInvisible() && !(entity instanceof ArmorStand)) {
                double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
                double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
                double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
                if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.armorLayerDistSq) {
                    headState.clear();
                    PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
                    return;
                }
            }
        }
        original.call(resolver, headState, stack, ctx, entity);
    }
}
