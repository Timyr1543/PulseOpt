package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 GUI TOOLTIP OPTIMIZATION (0/64 installed mods!):
 * Vanilla TooltipRenderUtil.getBackgroundSprite(customStyle) & getFrameSprite(customStyle) allocate
 * a new Identifier + String concatenation on every frame while hovering items with custom tooltip styles.
 * Caches the last resolved custom tooltip background & frame sprite Identifiers on the render thread!
 */
@Mixin(TooltipRenderUtil.class)
public abstract class TooltipRenderUtilFastMixin {
    @Unique
    private static Identifier pulseopt$lastBgKey;
    @Unique
    private static Identifier pulseopt$lastBgSprite;
    @Unique
    private static Identifier pulseopt$lastFrameKey;
    @Unique
    private static Identifier pulseopt$lastFrameSprite;

    @WrapMethod(method = "getBackgroundSprite")
    private static Identifier pulseopt$cacheCustomTooltipBg(Identifier style, Operation<Identifier> original) {
        if (style != null && FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && AdaptiveFpsGovernor.isRenderThread()) {
            if (style == pulseopt$lastBgKey && pulseopt$lastBgSprite != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return pulseopt$lastBgSprite;
            }
            Identifier resolved = original.call(style);
            pulseopt$lastBgKey = style;
            pulseopt$lastBgSprite = resolved;
            return resolved;
        }
        return original.call(style);
    }

    @WrapMethod(method = "getFrameSprite")
    private static Identifier pulseopt$cacheCustomTooltipFrame(Identifier style, Operation<Identifier> original) {
        if (style != null && FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && AdaptiveFpsGovernor.isRenderThread()) {
            if (style == pulseopt$lastFrameKey && pulseopt$lastFrameSprite != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return pulseopt$lastFrameSprite;
            }
            Identifier resolved = original.call(style);
            pulseopt$lastFrameKey = style;
            pulseopt$lastFrameSprite = resolved;
            return resolved;
        }
        return original.call(style);
    }
}
