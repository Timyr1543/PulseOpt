package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-COPY & DISTANT HELD-ITEM EXTRACTION SKIP (0.2.0-alpha):
 * 1. PURE ENGINE (0% visual loss on ALL presets): When both hands are empty (villagers, unarmed mobs,
 *    empty-handed hub players), skips 2x ItemModelResolver.updateForLiving() + 2x ItemStack.copy()!
 * 2. Distant LOD: Beyond heldItemLayerMaxDistance (where ItemInHandLayerMixin already skips drawing),
 *    skips 2x ItemModelResolver + 2x deep ItemStack.copy() (eliminates thousands of SkyBlock/RPG Lore NBT clones/sec!).
 * Always preserves LocalPlayer, invisible entities (SkyBlock Bonemerangs & pets!), and ArmorStands!
 */
@Mixin(ArmedEntityRenderState.class)
public abstract class ArmedEntityRenderStateMixin {

    @Inject(method = "extractArmedEntityRenderState", at = @At("HEAD"), cancellable = true)
    private static void pulseopt$fastArmedEntityExtract(
            LivingEntity entity,
            ArmedEntityRenderState renderState,
            ItemModelResolver itemModelResolver,
            float partialTick,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastDistantEquipmentExtract
                || entity == null || renderState == null) {
            return;
        }

        ItemStack rightStack = entity.getItemHeldByArm(HumanoidArm.RIGHT);
        ItemStack leftStack = entity.getItemHeldByArm(HumanoidArm.LEFT);

        // 1. PURE ENGINE (0% visual loss!): Both hands empty -> skip both ItemModelResolver dispatches & copies!
        if (rightStack.isEmpty() && leftStack.isEmpty()) {
            HumanoidArm mainArm = entity.getMainArm();
            renderState.mainArm = mainArm;
            renderState.attackArm = entity.swingingArm == InteractionHand.OFF_HAND ? mainArm.getOpposite() : mainArm;
            renderState.swingAnimationType = ItemStack.EMPTY.getSwingAnimation().type();
            renderState.attackTime = entity.getAttackAnim(partialTick);
            renderState.rightHandItemState.clear();
            renderState.leftHandItemState.clear();
            renderState.rightHandItemStack = ItemStack.EMPTY;
            renderState.leftHandItemStack = ItemStack.EMPTY;
            PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
            ci.cancel();
            return;
        }

        // 2. Distant held-item pre-extraction skip (protects LocalPlayer, invisible pets/weapons, and ArmorStands!)
        if (FrameThresholds.distantLayerCulling && AdaptiveFpsGovernor.hasCamera()
                && !(entity instanceof LocalPlayer)
                && !entity.isInvisible()
                && !(entity instanceof ArmorStand)) {
            double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.heldItemLayerDistSq) {
                HumanoidArm mainArm = entity.getMainArm();
                HumanoidArm attackArm = entity.swingingArm == InteractionHand.OFF_HAND ? mainArm.getOpposite() : mainArm;
                renderState.mainArm = mainArm;
                renderState.attackArm = attackArm;
                ItemStack attackStack = attackArm == HumanoidArm.RIGHT ? rightStack : leftStack;
                renderState.swingAnimationType = attackStack.getSwingAnimation().type();
                renderState.attackTime = entity.getAttackAnim(partialTick);
                renderState.rightHandItemState.clear();
                renderState.leftHandItemState.clear();
                renderState.rightHandItemStack = ItemStack.EMPTY;
                renderState.leftHandItemStack = ItemStack.EMPTY;
                PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.inc();
                ci.cancel();
            }
        }
    }
}
