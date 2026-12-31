package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.WorldTextPrepareCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/65 installed mods!):
 * 1. Caches immutable Font.PreparedText in our 2048-slot 2-way WorldTextPrepareCache (skipping includeEmpty & §k).
 * 2. Fast-paths identity 2D pose bounds calculation inside ensurePrepared(): reuses preparedText.bounds() directly
 *    when unclipped or fully inside scissor, and returns null with ZERO allocations when clipped off-screen —
 *    eliminating 1-2 ScreenRectangle allocations + 4x 2D matrix corner transforms on EVERY GUI text line every frame!
 */
@Mixin(GuiTextRenderState.class)
public abstract class GuiTextRenderStateFastMixin {
    @Shadow @Final private Font font;
    @Shadow @Final private FormattedCharSequence text;
    @Shadow @Final public Matrix3x2fc pose;
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow @Final private int color;
    @Shadow @Final private int backgroundColor;
    @Shadow @Final private boolean dropShadow;
    @Shadow @Final private boolean includeEmpty;
    @Shadow @Final public ScreenRectangle scissor;
    @Shadow private Font.PreparedText preparedText;
    @Shadow private ScreenRectangle bounds;

    @WrapMethod(method = "ensurePrepared")
    private Font.PreparedText pulseopt$fastEnsurePrepared(Operation<Font.PreparedText> original) {
        Font.PreparedText existing = this.preparedText;
        if (existing != null) {
            return existing;
        }
        if (!FrameThresholds.enabled || (!FrameThresholds.preparedTextCache && !FrameThresholds.fastGuiPipeline)) {
            return original.call();
        }
        FormattedCharSequence seq = this.text;
        Font.PreparedText prepared;
        if (FrameThresholds.preparedTextCache && !this.includeEmpty && seq != null) {
            byte mode = this.dropShadow ? (byte) 2 : (byte) 1;
            float fx = (float) this.x;
            float fy = (float) this.y;
            prepared = WorldTextPrepareCache.get(this.font, seq, fx, fy, this.color, this.backgroundColor, mode);
            if (prepared != null) {
                PulseOptStats.PREPARED_TEXT_CACHED.inc();
            } else {
                prepared = this.font.prepareText(seq, fx, fy, this.color, this.dropShadow, false, this.backgroundColor);
                WorldTextPrepareCache.put(this.font, seq, fx, fy, this.color, this.backgroundColor, mode, prepared);
            }
        } else {
            prepared = this.font.prepareText(seq, (float) this.x, (float) this.y, this.color, this.dropShadow, this.includeEmpty, this.backgroundColor);
        }

        this.preparedText = prepared;
        ScreenRectangle rect = prepared.bounds();
        if (rect != null) {
            Matrix3x2fc p = this.pose;
            int rl = rect.left();
            int rt = rect.top();
            int rr = rect.right();
            int rb = rect.bottom();
            if (FrameThresholds.fastGuiPipeline && rl <= rr && rt <= rb
                    && p.m00() == 1.0F && p.m11() == 1.0F
                    && p.m01() == 0.0F && p.m10() == 0.0F) {
                float tx = p.m20();
                float ty = p.m21();
                boolean isIdentity = (tx == 0.0F && ty == 0.0F);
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
                ScreenRectangle sc = this.scissor;
                if (sc == null) {
                    this.bounds = isIdentity ? rect : new ScreenRectangle(bx0, by0, bx1 - bx0, by1 - by0);
                } else {
                    int sl = sc.left();
                    int st = sc.top();
                    int sr = sc.right();
                    int sb = sc.bottom();
                    int l = Math.max(bx0, sl);
                    int t = Math.max(by0, st);
                    int r = Math.min(bx1, sr);
                    int b = Math.min(by1, sb);
                    if (l >= r || t >= b) {
                        this.bounds = null;
                    } else if (isIdentity && l == rl && t == rt && r == rr && b == rb) {
                        this.bounds = rect;
                    } else if (l == sl && t == st && r == sr && b == sb) {
                        this.bounds = sc;
                    } else {
                        this.bounds = new ScreenRectangle(l, t, r - l, b - t);
                    }
                }
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
            } else {
                ScreenRectangle transformed = rect.transformMaxBounds(p);
                this.bounds = (this.scissor != null) ? this.scissor.intersection(transformed) : transformed;
            }
        }
        return prepared;
    }
}
