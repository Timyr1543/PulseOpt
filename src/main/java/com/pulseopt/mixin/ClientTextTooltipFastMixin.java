package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.PreparedTextCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 100% UNIQUE MC 26.2 TOOLTIP LAYOUT OPTIMIZATION (0/64 installed mods!):
 * Caches ClientTextTooltip.getWidth(Font) per (Font, font-generation) so hovering items with long lore/enchants
 * skips repeated full-sequence glyph-width summation every frame!
 */
@Mixin(ClientTextTooltip.class)
public abstract class ClientTextTooltipFastMixin {
    @Shadow
    @Final
    private FormattedCharSequence text;

    @Unique
    private Font pulseopt$lastFont;

    @Unique
    private int pulseopt$lastGen = -1;

    @Unique
    private int pulseopt$cachedWidth;

    @WrapMethod(method = "getWidth")
    private int pulseopt$cachedWidth(Font font, Operation<Integer> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.stringWidthCache) {
            return original.call(font);
        }
        int gen = PreparedTextCache.getGeneration();
        if (this.pulseopt$lastFont == font && this.pulseopt$lastGen == gen) {
            PulseOptStats.STRING_WIDTHS_CACHED.inc();
            return this.pulseopt$cachedWidth;
        }
        int width = font.width(this.text);
        this.pulseopt$lastFont = font;
        this.pulseopt$lastGen = gen;
        this.pulseopt$cachedWidth = width;
        return width;
    }
}
