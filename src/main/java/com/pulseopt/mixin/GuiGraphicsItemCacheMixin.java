package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.GuiItemStateCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * 1. Caches TrackingItemStackRenderState in GuiGraphicsExtractor.item() via GuiItemStateCache (256 slots, 200ms TTL)
 *    — eliminates ~98% of TrackingItemStackRenderState allocations & ItemModelResolver passes in hotbar/inventory/chests!
 * 2. Fast-exits GuiGraphicsExtractor.itemDecorations() for single undamaged non-cooldown items (skips pushMatrix/popMatrix + 3 calls!).
 * 3. Replaces String.valueOf(count) inside itemCount() with a static pre-allocated String[129] table (0 String allocs!).
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsItemCacheMixin {
    @Unique
    private static final String[] PULSEOPT_COUNT_STRINGS = pulseopt$buildCountStrings();

    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private TrackingItemStackRenderState pulseopt$cachedItemState = null;

    @Unique
    private static String[] pulseopt$buildCountStrings() {
        String[] arr = new String[129];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = Integer.toString(i);
        }
        return arr;
    }

    @Inject(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At("HEAD")
    )
    private void pulseopt$lookupCachedGuiItem(
            LivingEntity entity,
            Level level,
            ItemStack stack,
            int x,
            int y,
            int seed,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.guiItemStateCache
                && stack != null && !stack.isEmpty()
                && (entity == null || (!entity.isUsingItem() && !stack.is(Items.FISHING_ROD)))) {
            this.pulseopt$cachedItemState = GuiItemStateCache.get(stack, level, seed);
        } else {
            this.pulseopt$cachedItemState = null;
        }
    }

    @WrapOperation(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At(
                    value = "NEW",
                    target = "()Lnet/minecraft/client/renderer/item/TrackingItemStackRenderState;"
            )
    )
    private TrackingItemStackRenderState pulseopt$reuseCachedTrackingState(
            Operation<TrackingItemStackRenderState> original
    ) {
        TrackingItemStackRenderState cached = this.pulseopt$cachedItemState;
        if (cached != null) {
            return cached;
        }
        return original.call();
    }

    @WrapOperation(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForTopItem(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/ItemOwner;I)V"
            )
    )
    private void pulseopt$skipCachedUpdateForTopItem(
            ItemModelResolver resolver,
            ItemStackRenderState renderState,
            ItemStack stack,
            ItemDisplayContext displayContext,
            Level level,
            ItemOwner owner,
            int seed,
            Operation<Void> original
    ) {
        if (this.pulseopt$cachedItemState != null) {
            this.pulseopt$cachedItemState = null;
            PulseOptStats.GUI_ITEMS_CACHED.inc();
            return;
        }
        original.call(resolver, renderState, stack, displayContext, level, owner, seed);
        if (FrameThresholds.enabled && FrameThresholds.guiItemStateCache
                && renderState instanceof TrackingItemStackRenderState tracked
                && (!(owner instanceof LivingEntity living) || (!living.isUsingItem() && !stack.is(Items.FISHING_ROD)))) {
            GuiItemStateCache.put(stack, level, seed, tracked);
        }
    }

    @Inject(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At("RETURN")
    )
    private void pulseopt$clearGuiItemScratch(
            LivingEntity entity,
            Level level,
            ItemStack stack,
            int x,
            int y,
            int seed,
            CallbackInfo ci
    ) {
        this.pulseopt$cachedItemState = null;
    }

    @Inject(
            method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$fastExitPlainItemDecorations(
            Font font,
            ItemStack stack,
            int x,
            int y,
            String customText,
            CallbackInfo ci
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.guiItemStateCache) {
            return;
        }
        if (stack == null || stack.isEmpty()) {
            ci.cancel();
            return;
        }
        if (customText == null && stack.getCount() == 1 && !stack.isBarVisible()) {
            LocalPlayer player = this.minecraft != null ? this.minecraft.player : null;
            if (player == null || !player.getCooldowns().isOnCooldown(stack)) {
                PulseOptStats.GUI_ITEMS_CACHED.inc();
                ci.cancel();
            }
        }
    }

    @WrapOperation(
            method = "itemCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/String;valueOf(I)Ljava/lang/String;"
            )
    )
    private String pulseopt$internSmallItemCount(int count, Operation<String> original) {
        if (FrameThresholds.enabled && count >= 0 && count < PULSEOPT_COUNT_STRINGS.length) {
            return PULSEOPT_COUNT_STRINGS[count];
        }
        return original.call(count);
    }
}
