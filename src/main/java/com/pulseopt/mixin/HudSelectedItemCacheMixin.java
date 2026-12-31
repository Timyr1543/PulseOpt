package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.PreparedTextCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * Caches the formatted MutableComponent + width in Hud.extractSelectedItemName(),
 * eliminating per-frame Component.empty().append(...).withStyle(...) allocations when switching hotbar items
 * AND allowing PreparedTextCache to hit on the same Component reference!
 */
@Mixin(Hud.class)
public abstract class HudSelectedItemCacheMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private int toolHighlightTimer;

    @Shadow
    private ItemStack lastToolHighlight;

    @Shadow
    public abstract Font getFont();

    @Unique
    private ItemStack pulseopt$cachedStack = null;
    @Unique
    private Component pulseopt$cachedHoverName = null;
    @Unique
    private Component pulseopt$cachedFormatted = null;
    @Unique
    private int pulseopt$cachedWidth = 0;
    @Unique
    private int pulseopt$cachedFontGen = -1;

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cachedSelectedItemName(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.preparedTextCache) {
            return;
        }
        if (this.toolHighlightTimer <= 0 || this.lastToolHighlight == null || this.lastToolHighlight.isEmpty()) {
            ci.cancel();
            return;
        }
        if (this.minecraft == null || this.minecraft.gameMode == null) {
            return;
        }

        int alpha = (int) ((float) this.toolHighlightTimer * 256.0F / 10.0F);
        if (alpha > 255) {
            alpha = 255;
        }
        if (alpha <= 0) {
            ci.cancel();
            return;
        }

        Font font = this.getFont();
        ItemStack stack = this.lastToolHighlight;
        Component hover = stack.getHoverName();
        int fontGen = PreparedTextCache.getGeneration();

        if (stack != this.pulseopt$cachedStack
                || hover != this.pulseopt$cachedHoverName
                || fontGen != this.pulseopt$cachedFontGen
                || this.pulseopt$cachedFormatted == null) {
            MutableComponent formatted = Component.empty().append(hover).withStyle(stack.getRarity().color());
            if (stack.has(DataComponents.CUSTOM_NAME)) {
                formatted.withStyle(ChatFormatting.ITALIC);
            }
            this.pulseopt$cachedStack = stack;
            this.pulseopt$cachedHoverName = hover;
            this.pulseopt$cachedFormatted = formatted;
            this.pulseopt$cachedWidth = font.width(formatted);
            this.pulseopt$cachedFontGen = fontGen;
        } else {
            PulseOptStats.PREPARED_TEXT_CACHED.inc();
        }

        int width = this.pulseopt$cachedWidth;
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() - 59;
        if (!this.minecraft.gameMode.canHurtPlayer()) {
            y += 14;
        }
        graphics.textWithBackdrop(font, this.pulseopt$cachedFormatted, x, y, width, ARGB.white(alpha));
        ci.cancel();
    }

    @Inject(method = "onDisconnected", at = @At("TAIL"))
    private void pulseopt$clearSelectedItemCache(CallbackInfo ci) {
        this.pulseopt$cachedStack = null;
        this.pulseopt$cachedHoverName = null;
        this.pulseopt$cachedFormatted = null;
        this.pulseopt$cachedWidth = 0;
    }
}
