package com.pulseopt.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2fc;

/**
 * Single reusable Font.GlyphVisitor used by GuiRendererFastMixin to eliminate
 * 15,000-50,000 new GuiRenderer$1 allocations/sec in GuiRenderer.prepareText().
 */
public final class ReusableGuiGlyphVisitor implements Font.GlyphVisitor {
    private GuiRenderState renderState;
    private Matrix3x2fc pose;
    private ScreenRectangle scissor;

    public void set(GuiRenderState renderState, Matrix3x2fc pose, ScreenRectangle scissor) {
        this.renderState = renderState;
        this.pose = pose;
        this.scissor = scissor;
    }

    public void clear() {
        this.renderState = null;
        this.pose = null;
        this.scissor = null;
    }

    @Override
    public void acceptRenderable(TextRenderable renderable) {
        this.renderState.addGlyphToCurrentLayer(new GlyphRenderState(this.pose, renderable, this.scissor));
    }
}
