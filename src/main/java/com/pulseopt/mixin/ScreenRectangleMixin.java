package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * PURE ENGINE 0-ALLOC GUI TRANSFORM (0.3.0-alpha):
 * Eliminates 2-4 heap Vector2f allocations (and ScreenRectangle + ScreenPosition on identity poses!)
 * inside ScreenRectangle.transformAxisAligned() & transformMaxBounds(), which run for EVERY GUI quad,
 * icon, slot, heart, text glyph, and button every single frame!
 */
@Mixin(ScreenRectangle.class)
public abstract class ScreenRectangleMixin {
    @Shadow
    public abstract int left();

    @Shadow
    public abstract int top();

    @Shadow
    public abstract int right();

    @Shadow
    public abstract int bottom();

    @Shadow
    public abstract int width();

    @Shadow
    public abstract int height();

    @WrapMethod(method = "transformAxisAligned")
    private ScreenRectangle pulseopt$zeroAllocTransformAxisAligned(Matrix3x2fc pose, Operation<ScreenRectangle> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || pose == null) {
            return original.call(pose);
        }
        float m00 = pose.m00();
        float m11 = pose.m11();
        float m01 = pose.m01();
        float m10 = pose.m10();
        float m20 = pose.m20();
        float m21 = pose.m21();

        if (m00 == 1.0F && m11 == 1.0F && m01 == 0.0F && m10 == 0.0F) {
            if (m20 == 0.0F && m21 == 0.0F) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return (ScreenRectangle) (Object) this;
            }
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            float x0 = this.left() + m20;
            float y0 = this.top() + m21;
            return new ScreenRectangle(
                    Mth.floor(x0),
                    Mth.floor(y0),
                    Mth.floor((this.right() + m20) - x0),
                    Mth.floor((this.bottom() + m21) - y0)
            );
        }

        float l = this.left();
        float t = this.top();
        float r = this.right();
        float b = this.bottom();
        float x0 = m00 * l + m10 * t + m20;
        float y0 = m01 * l + m11 * t + m21;
        float x1 = m00 * r + m10 * b + m20;
        float y1 = m01 * r + m11 * b + m21;
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
        return new ScreenRectangle(Mth.floor(x0), Mth.floor(y0), Mth.floor(x1 - x0), Mth.floor(y1 - y0));
    }

    @WrapMethod(method = "transformMaxBounds")
    private ScreenRectangle pulseopt$zeroAllocTransformMaxBounds(Matrix3x2fc pose, Operation<ScreenRectangle> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || pose == null) {
            return original.call(pose);
        }
        float m00 = pose.m00();
        float m11 = pose.m11();
        float m01 = pose.m01();
        float m10 = pose.m10();
        float m20 = pose.m20();
        float m21 = pose.m21();

        if (m00 == 1.0F && m11 == 1.0F && m01 == 0.0F && m10 == 0.0F) {
            int l = this.left();
            int t = this.top();
            int r = this.right();
            int b = this.bottom();
            int minL = Math.min(l, r);
            int maxR = Math.max(l, r);
            int minT = Math.min(t, b);
            int maxB = Math.max(t, b);
            if (m20 == 0.0F && m21 == 0.0F) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                if (l <= r && t <= b) {
                    return (ScreenRectangle) (Object) this;
                }
                return new ScreenRectangle(minL, minT, maxR - minL, maxB - minT);
            }
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            float x0 = minL + m20;
            float y0 = minT + m21;
            float x1 = maxR + m20;
            float y1 = maxB + m21;
            return new ScreenRectangle(Mth.floor(x0), Mth.floor(y0), Mth.ceil(x1 - x0), Mth.ceil(y1 - y0));
        }

        float l = this.left();
        float t = this.top();
        float r = this.right();
        float b = this.bottom();

        float tlX = m00 * l + m10 * t + m20;
        float tlY = m01 * l + m11 * t + m21;
        float trX = m00 * r + m10 * t + m20;
        float trY = m01 * r + m11 * t + m21;
        float blX = m00 * l + m10 * b + m20;
        float blY = m01 * l + m11 * b + m21;
        float brX = m00 * r + m10 * b + m20;
        float brY = m01 * r + m11 * b + m21;

        float minX = Math.min(Math.min(tlX, blX), Math.min(trX, brX));
        float maxX = Math.max(Math.max(tlX, blX), Math.max(trX, brX));
        float minY = Math.min(Math.min(tlY, blY), Math.min(trY, brY));
        float maxY = Math.max(Math.max(tlY, blY), Math.max(trY, brY));

        PulseOptStats.GUI_PIPELINE_SAVED.inc();
        return new ScreenRectangle(Mth.floor(minX), Mth.floor(minY), Mth.ceil(maxX - minX), Mth.ceil(maxY - minY));
    }

    @WrapMethod(method = "intersection")
    private ScreenRectangle pulseopt$zeroAllocIntersection(ScreenRectangle other, Operation<ScreenRectangle> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || other == null) {
            return original.call(other);
        }
        int al = this.left();
        int at = this.top();
        int ar = this.right();
        int ab = this.bottom();
        int bl = other.left();
        int bt = other.top();
        int br = other.right();
        int bb = other.bottom();
        int l = Math.max(al, bl);
        int t = Math.max(at, bt);
        int r = Math.min(ar, br);
        int b = Math.min(ab, bb);
        if (l >= r || t >= b) {
            return null;
        }
        if (l == al && t == at && r == ar && b == ab) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return (ScreenRectangle) (Object) this;
        }
        if (l == bl && t == bt && r == br && b == bb) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return other;
        }
        return new ScreenRectangle(l, t, r - l, b - t);
    }

    @WrapMethod(method = "overlaps")
    private boolean pulseopt$fastOverlaps(ScreenRectangle other, Operation<Boolean> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline || other == null) {
            return original.call(other);
        }
        return Math.max(this.left(), other.left()) <= Math.min(this.right() - 1, other.right() - 1)
                && Math.max(this.top(), other.top()) <= Math.min(this.bottom() - 1, other.bottom() - 1);
    }
}
