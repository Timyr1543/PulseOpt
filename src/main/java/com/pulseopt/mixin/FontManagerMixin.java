package com.pulseopt.mixin;

import com.pulseopt.client.BlockEntityStateCache;
import com.pulseopt.client.BlockTintFastCache;
import com.pulseopt.client.ComponentWrapHelper;
import com.pulseopt.client.DistantEntityStateCache;
import com.pulseopt.client.EntityShadowCache;
import com.pulseopt.client.GroundItemStateCache;
import com.pulseopt.client.GuiItemStateCache;
import com.pulseopt.client.LightCache;
import com.pulseopt.client.PreparedTextCache;
import com.pulseopt.client.StringVisualOrderCache;
import com.pulseopt.client.StringWidthCache;
import com.pulseopt.client.WallOcclusionCuller;
import com.pulseopt.client.WorldTextPrepareCache;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Instantly invalidates PulseOpt's font, GUI item, and occlusion caches whenever resource packs reload or font options change.
 */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {

    @Inject(method = "apply", at = @At("TAIL"))
    private void pulseopt$onFontReload(CallbackInfo ci) {
        StringWidthCache.invalidateAll();
        StringVisualOrderCache.clearNow();
        PreparedTextCache.invalidateAll();
        ComponentWrapHelper.clearNow();
        WorldTextPrepareCache.clearNow();
        BlockTintFastCache.clearNow();
        LightCache.clearAll();
        EntityShadowCache.clearAll();
        GuiItemStateCache.clearNow();
        GroundItemStateCache.clearNow();
        BlockEntityStateCache.clearNow();
        DistantEntityStateCache.clearNow();
        WallOcclusionCuller.clearNow();
    }

    @Inject(method = "updateOptions", at = @At("TAIL"))
    private void pulseopt$onFontOptionsUpdate(Options options, CallbackInfo ci) {
        StringWidthCache.invalidateAll();
        StringVisualOrderCache.clearNow();
        PreparedTextCache.invalidateAll();
        ComponentWrapHelper.clearNow();
        WorldTextPrepareCache.clearNow();
    }
}
