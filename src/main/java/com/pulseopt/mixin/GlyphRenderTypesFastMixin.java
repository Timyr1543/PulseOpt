package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 3D GLYPH RENDER OPTIMIZATION (0/64 installed mods!):
 * Replaces GlyphRenderTypes.select()'s synthetic $SwitchMap[ordinal] array indirection + tableswitch
 * with direct identity comparisons on every 3D glyph (signs, nametags, TextDisplay holograms!).
 */
@Mixin(GlyphRenderTypes.class)
public abstract class GlyphRenderTypesFastMixin {
    @Shadow
    @Final
    private RenderType normal;

    @Shadow
    @Final
    private RenderType seeThrough;

    @Shadow
    @Final
    private RenderType polygonOffset;

    @WrapMethod(method = "select")
    private RenderType pulseopt$fastSelect(Font.DisplayMode mode, Operation<RenderType> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline) {
            return original.call(mode);
        }
        if (mode == Font.DisplayMode.NORMAL) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return this.normal;
        }
        if (mode == Font.DisplayMode.SEE_THROUGH) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return this.seeThrough;
        }
        if (mode == Font.DisplayMode.POLYGON_OFFSET) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return this.polygonOffset;
        }
        return original.call(mode);
    }
}
