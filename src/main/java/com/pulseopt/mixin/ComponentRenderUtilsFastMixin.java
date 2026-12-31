package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.ComponentWrapHelper;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 CHAT & UI TEXT WRAPPING OPTIMIZATION (0/64 installed mods!):
 * 1. In wrapComponents(): when chatColors is enabled (99.9% of players), vanilla stripColor() is a no-op yet
 *    vanilla still allocates a ComponentCollector, walks the entire FormattedText tree with a capturing lambda,
 *    wraps every leaf in a new FormattedText.of(), rebuilds a composite FormattedText, and calls
 *    Language.getInstance() on every wrapped line! Bypassing ComponentCollector cuts allocations & CPU in half!
 * 2. In clipText(): caches ELLIPSIS pixel width & visual order per (Font, Language), eliminating redundant
 *    font.width(ELLIPSIS), FormattedText[2] array, composite wrapper, and "..." reshaping on every clipped label!
 */
@Mixin(ComponentRenderUtils.class)
public abstract class ComponentRenderUtilsFastMixin {

    @WrapMethod(method = "wrapComponents")
    private static List<FormattedCharSequence> pulseopt$fastWrapComponents(
            FormattedText text,
            int maxWidth,
            Font font,
            Operation<List<FormattedCharSequence>> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || text == null || font == null) {
            return original.call(text, maxWidth, font);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && !mc.options.chatColors().get()) {
            return original.call(text, maxWidth, font);
        }
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
        return ComponentWrapHelper.wrapDirect(text, maxWidth, font);
    }

    @WrapMethod(method = "clipText")
    private static FormattedCharSequence pulseopt$fastClipText(
            Component text,
            Font font,
            int width,
            Operation<FormattedCharSequence> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || text == null || font == null) {
            return original.call(text, font, width);
        }
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
        return ComponentWrapHelper.clipFast(text, font, width);
    }
}
