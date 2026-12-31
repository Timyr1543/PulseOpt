package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.TiledBlitRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 GUI RENDER-STATE OPTIMIZATION (0/65 installed mods!):
 * 1. Fast-paths TiledBlitRenderState.getBounds() on identity 2D pose (nine-sliced buttons, sliders, windows, bars),
 *    skipping transformMaxBounds() + intermediate ScreenRectangle allocations (0 allocs when clipped!).
 * 2. Fast-paths TiledBlitRenderState.buildVertices() on identity pose, hoisting record fields out of inner tile loops
 *    and emitting vertices directly without 4x addVertexWith2DPose matrix multiplies per tile!
 */
@Mixin(TiledBlitRenderState.class)
public abstract class TiledBlitRenderStateFastMixin {
    @Shadow @Final private Matrix3x2f pose;
    @Shadow @Final private int tileWidth;
    @Shadow @Final private int tileHeight;
    @Shadow @Final private int x0;
    @Shadow @Final private int y0;
    @Shadow @Final private int x1;
    @Shadow @Final private int y1;
    @Shadow @Final private float u0;
    @Shadow @Final private float u1;
    @Shadow @Final private float v0;
    @Shadow @Final private float v1;
    @Shadow @Final private int color;

    @WrapMethod(method = "getBounds")
    private static ScreenRectangle pulseopt$fastTiledBlitBounds(
            int x0, int y0, int x1, int y1, Matrix3x2f pose, ScreenRectangle scissor,
            Operation<ScreenRectangle> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && x1 >= x0 && y1 >= y0
                && pose.m00() == 1.0f && pose.m11() == 1.0f
                && pose.m01() == 0.0f && pose.m10() == 0.0f) {
            float tx = pose.m20();
            float ty = pose.m21();
            int bx0, by0, bx1, by1;
            if (tx == 0.0f && ty == 0.0f) {
                bx0 = x0;
                by0 = y0;
                bx1 = x1;
                by1 = y1;
            } else {
                float fx0 = x0 + tx;
                float fy0 = y0 + ty;
                bx0 = Mth.floor(fx0);
                by0 = Mth.floor(fy0);
                bx1 = bx0 + Mth.ceil((x1 + tx) - fx0);
                by1 = by0 + Mth.ceil((y1 + ty) - fy0);
            }
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            if (scissor == null) {
                return new ScreenRectangle(bx0, by0, bx1 - bx0, by1 - by0);
            }
            int sl = scissor.left();
            int st = scissor.top();
            int sr = scissor.right();
            int sb = scissor.bottom();
            int l = Math.max(bx0, sl);
            int t = Math.max(by0, st);
            int r = Math.min(bx1, sr);
            int b = Math.min(by1, sb);
            if (l >= r || t >= b) {
                return null;
            }
            if (l == sl && t == st && r == sr && b == sb) {
                return scissor;
            }
            return new ScreenRectangle(l, t, r - l, b - t);
        }
        return original.call(x0, y0, x1, y1, pose, scissor);
    }

    @WrapMethod(method = "buildVertices")
    private void pulseopt$fastIdentityTiledBlitVertices(VertexConsumer vc, Operation<Void> original) {
        Matrix3x2f p = this.pose;
        int tw = this.tileWidth;
        int th = this.tileHeight;
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && tw > 0 && th > 0
                && p.m00() == 1.0f && p.m11() == 1.0f
                && p.m01() == 0.0f && p.m10() == 0.0f) {
            float tx = p.m20();
            float ty = p.m21();
            int bx0 = this.x0;
            int by0 = this.y0;
            int totalW = this.x1 - bx0;
            int totalH = this.y1 - by0;
            float fu0 = this.u0;
            float fu1 = this.u1;
            float fv0 = this.v0;
            float fv1 = this.v1;
            int col = this.color;
            float invTw = 1.0f / (float) tw;
            float invTh = 1.0f / (float) th;

            for (int dx = 0; dx < totalW; dx += tw) {
                int remW = totalW - dx;
                int curW;
                float curU1;
                if (tw <= remW) {
                    curW = tw;
                    curU1 = fu1;
                } else {
                    curW = remW;
                    curU1 = Mth.lerp((float) remW * invTw, fu0, fu1);
                }
                float px0 = (float) (bx0 + dx) + tx;
                float px1 = (float) (bx0 + dx + curW) + tx;

                for (int dy = 0; dy < totalH; dy += th) {
                    int remH = totalH - dy;
                    int curH;
                    float curV1;
                    if (th <= remH) {
                        curH = th;
                        curV1 = fv1;
                    } else {
                        curH = remH;
                        curV1 = Mth.lerp((float) remH * invTh, fv0, fv1);
                    }
                    float py0 = (float) (by0 + dy) + ty;
                    float py1 = (float) (by0 + dy + curH) + ty;

                    vc.addVertex(px0, py0, 0.0F).setUv(fu0, fv0).setColor(col);
                    vc.addVertex(px0, py1, 0.0F).setUv(fu0, curV1).setColor(col);
                    vc.addVertex(px1, py1, 0.0F).setUv(curU1, curV1).setColor(col);
                    vc.addVertex(px1, py0, 0.0F).setUv(curU1, fv0).setColor(col);
                }
            }
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return;
        }
        original.call(vc);
    }
}
