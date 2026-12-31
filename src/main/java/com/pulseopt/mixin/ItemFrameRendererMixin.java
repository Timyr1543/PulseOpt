package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Smart ItemFrame Inner-Item / Map Pre-Extraction LOD (0.2.0-alpha, 0-Alloc — ZERO @Share LocalBooleanRef!):
 * - Skips ItemModelResolver.updateForNonLiving() AND MapRenderer.extractRenderState() BEFORE extraction
 *   on empty or distant storage-wall ItemFrames!
 * - Keeps frames cleanly visible on walls and protects close-up storage walls (floor >= 12m).
 */
@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameRendererMixin<T extends ItemFrame> {
    @Unique
    private boolean pulseopt$skipCurrentFrame = false;

    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForNonLiving(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/Entity;)V"
            )
    )
    private void pulseopt$skipDistantItemFrameModelResolve(
            ItemModelResolver resolver,
            ItemStackRenderState itemState,
            ItemStack stack,
            ItemDisplayContext displayContext,
            Entity entity,
            Operation<Void> original
    ) {
        this.pulseopt$skipCurrentFrame = false;
        if (stack == null || stack.isEmpty()) {
            itemState.clear();
            return;
        }
        if (FrameThresholds.enabled && FrameThresholds.cullDistantItemFrameItems
                && entity != null && AdaptiveFpsGovernor.hasCamera()) {
            double dx = entity.getX() - AdaptiveFpsGovernor.getCamX();
            double dy = entity.getY() - AdaptiveFpsGovernor.getCamY();
            double dz = entity.getZ() - AdaptiveFpsGovernor.getCamZ();
            if ((dx * dx + dy * dy + dz * dz) > FrameThresholds.itemFrameItemDistSq) {
                itemState.clear();
                this.pulseopt$skipCurrentFrame = true;
                PulseOptStats.ITEM_FRAME_LOD_SAVED.inc();
                return;
            }
        }
        original.call(resolver, itemState, stack, displayContext, entity);
    }

    @WrapOperation(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MapRenderer;extractRenderState(Lnet/minecraft/world/level/saveddata/maps/MapId;Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;Lnet/minecraft/client/renderer/state/MapRenderState;)V"
            )
    )
    private void pulseopt$skipDistantItemFrameMapExtract(
            MapRenderer mapRenderer,
            MapId mapId,
            MapItemSavedData mapData,
            MapRenderState mapState,
            Operation<Void> original
    ) {
        if (this.pulseopt$skipCurrentFrame) {
            return;
        }
        original.call(mapRenderer, mapId, mapData, mapState);
    }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At("TAIL")
    )
    private void pulseopt$clearDistantMapId(
            T entity,
            ItemFrameRenderState renderState,
            float partialTick,
            CallbackInfo ci
    ) {
        if (this.pulseopt$skipCurrentFrame) {
            this.pulseopt$skipCurrentFrame = false;
            if (renderState != null) {
                renderState.mapId = null;
            }
        }
    }
}
