package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.PreparedTextCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * PURE ENGINE 0-ALLOC (0.3.0-alpha):
 * Caches immutable Font.PreparedText for 3D floating nametags & holograms using O(1) identity lookup
 * and @WrapMethod (ZERO LocalBooleanRef, ZERO CallbackInfoReturnable, ZERO volatile reads!).
 */
@Mixin(NameTagFeatureRenderer.class)
public abstract class NameTagFeatureRendererMixin {

    @WrapMethod(method = "prepareText")
    private static Font.PreparedText pulseopt$cachedNameTagText(
            Font font,
            NameTagFeatureRenderer.Submit submit,
            Operation<Font.PreparedText> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.preparedTextCache || font == null || submit == null) {
            return original.call(font, submit);
        }
        Font.PreparedText cached = PreparedTextCache.getNameTag(
                font, submit.text(), submit.x(), submit.y(), submit.color(), submit.backgroundColor()
        );
        if (cached != null) {
            PulseOptStats.PREPARED_TEXT_CACHED.inc();
            return cached;
        }
        Font.PreparedText computed = original.call(font, submit);
        PreparedTextCache.putNameTag(
                font, submit.text(), submit.x(), submit.y(), submit.color(), submit.backgroundColor(), computed
        );
        return computed;
    }
}
