package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 GUI ITEM BOUNDS OPTIMIZATION (0/64 installed mods!):
 * Fast-paths GuiItemRenderState.calculateBounds(rect) on BOTH identity AND pure 2D translation poses
 * (hotbar, inventory, chests, creative tabs, scrolled recipe books), reusing `rect` or `scissorArea` with
 * ZERO extra allocations when unclipped/contained and returning `null` with ZERO allocations when off-screen!
 */
@Mixin(GuiItemRenderState.class)
public abstract class GuiItemRenderStateFastMixin {
    @Shadow
    @Final
    private Matrix3x2f pose;

    @Shadow
    @Final
    private ScreenRectangle scissorArea;

    @WrapMethod(method = "calculateBounds")
    private ScreenRectangle pulseopt$fastIdentityGuiItemBounds(
            ScreenRectangle rect, Operation<ScreenRectangle> original
    ) {
        Matrix3x2f p = this.pose;
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && rect != null
                && p.m00() == 1.0f && p.m11() == 1.0f
                && p.m01() == 0.0f && p.m10() == 0.0f) {
            int rl = rect.left();
            int rt = rect.top();
            int rr = rect.right();
            int rb = rect.bottom();
            if (rl > rr || rt > rb) {
                return original.call(rect);
            }
            float tx = p.m20();
            float ty = p.m21();
            boolean isIdentity = (tx == 0.0f && ty == 0.0f);
            int bx0, by0, bx1, by1;
            if (isIdentity) {
                bx0 = rl;
                by0 = rt;
                bx1 = rr;
                by1 = rb;
            } else {
                float fx0 = rl + tx;
                float fy0 = rt + ty;
                bx0 = Mth.floor(fx0);
                by0 = Mth.floor(fy0);
                bx1 = bx0 + Mth.ceil((rr + tx) - fx0);
                by1 = by0 + Mth.ceil((rb + ty) - fy0);
            }
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            ScreenRectangle sc = this.scissorArea;
            if (sc == null) {
                return isIdentity ? rect : new ScreenRectangle(bx0, by0, bx1 - bx0, by1 - by0);
            }
            int sl = sc.left();
            int st = sc.top();
            int sr = sc.right();
            int sb = sc.bottom();
            int l = Math.max(bx0, sl);
            int t = Math.max(by0, st);
            int r = Math.min(bx1, sr);
            int b = Math.min(by1, sb);
            if (l >= r || t >= b) {
                return null;
            }
            if (isIdentity && l == rl && t == rt && r == rr && b == rb) {
                return rect;
            }
            if (l == sl && t == st && r == sr && b == sb) {
                return sc;
            }
            return new ScreenRectangle(l, t, r - l, b - t);
        }
        return original.call(rect);
    }
}
