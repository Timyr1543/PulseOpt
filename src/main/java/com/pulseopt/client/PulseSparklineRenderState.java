package com.pulseopt.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;

/**
 * PulseOpt 0.3.0-alpha Zero-Overhead Batched Sparkline Element:
 * Emits the entire HUD frame-time sparkline (background + 4 border lines + up to 56 bars)
 * as ONE single GuiElementRenderState instead of 61 separate graphics.fill() submissions!
 * Eliminates ~60 ScreenRectangle/ScreenPosition/ColoredRectangleRenderState/Matrix3x2f allocs
 * and ~1,800 O(N^2) intersection checks per frame from PulseOpt's own HUD!
 */
public final class PulseSparklineRenderState implements GuiElementRenderState {
    private static final Matrix3x2f IDENTITY = new Matrix3x2f();

    private final int x;
    private final int y;
    private final int w;
    private final int h;
    private final int barCount;
    private final int[] barTops;
    private final int[] barColors;
    private final ScreenRectangle bounds;

    public PulseSparklineRenderState(int x, int y, int w, int h, int barCount, int[] barTops, int[] barColors) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.barCount = barCount;
        this.barTops = barTops;
        this.barColors = barColors;
        this.bounds = new ScreenRectangle(x, y, w, h);
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        int x0 = this.x;
        int y0 = this.y;
        int x1 = x0 + this.w;
        int y1 = y0 + this.h;

        // Background
        putQuad(vc, x0, y0, x1, y1, 0xB80A0F18);

        // 1px border (top, bottom, left, right)
        int bc = 0x44334155;
        putQuad(vc, x0, y0, x1, y0 + 1, bc);
        putQuad(vc, x0, y1 - 1, x1, y1, bc);
        putQuad(vc, x0, y0 + 1, x0 + 1, y1 - 1, bc);
        putQuad(vc, x1 - 1, y0 + 1, x1, y1 - 1, bc);

        // All sparkline bars in a single contiguous vertex stream
        int baseBottom = y1 - 2;
        int count = this.barCount;
        int[] tops = this.barTops;
        int[] colors = this.barColors;
        for (int i = 0; i < count; i++) {
            int bx = x0 + 2 + (i << 1);
            putQuad(vc, bx, tops[i], bx + 1, baseBottom, colors[i]);
        }
    }

    private static void putQuad(VertexConsumer vc, float x0, float y0, float x1, float y1, int color) {
        vc.addVertexWith2DPose(IDENTITY, x0, y0).setColor(color);
        vc.addVertexWith2DPose(IDENTITY, x0, y1).setColor(color);
        vc.addVertexWith2DPose(IDENTITY, x1, y1).setColor(color);
        vc.addVertexWith2DPose(IDENTITY, x1, y0).setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return this.bounds;
    }
}
