package com.pulseopt.client;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3fc;

/**
 * Immutable precomputed matrix & quaternion cache for an immutable ItemTransform record.
 * Replaces per-item new Quaternionf() + 6x sin/cos + 4 PoseStack matrix ops with a single
 * precomputed Matrix4f.mul() + Matrix3f.mul() (for uniform positive scales, 99.5% of MC items!).
 */
public final class ItemTransformCache {
    private static final float DEG_TO_RAD = 0.017453292F;

    public final boolean uniformPositiveScale;
    public final boolean hasRotation;
    public final boolean hasTranslation;
    public final boolean hasScale;

    public final float tx, ty, tz;
    public final float sx, sy, sz;

    public final Matrix4f rightMat;
    public final Matrix4f leftMat;
    public final Matrix3f rightNorm;
    public final Matrix3f leftNorm;
    public final Quaternionf rightQuat;
    public final Quaternionf leftQuat;

    public ItemTransformCache(Vector3fc rotation, Vector3fc translation, Vector3fc scale) {
        float rx = rotation.x();
        float ry = rotation.y();
        float rz = rotation.z();
        this.tx = translation.x();
        this.ty = translation.y();
        this.tz = translation.z();
        this.sx = scale.x();
        this.sy = scale.y();
        this.sz = scale.z();

        this.hasRotation = (rx != 0.0F || ry != 0.0F || rz != 0.0F);
        this.hasTranslation = (this.tx != 0.0F || this.ty != 0.0F || this.tz != 0.0F);
        this.hasScale = (this.sx != 1.0F || this.sy != 1.0F || this.sz != 1.0F);
        this.uniformPositiveScale = (this.sx == this.sy && this.sy == this.sz && this.sx > 0.0F && Float.isFinite(this.sx));

        if (this.hasRotation) {
            this.rightQuat = new Quaternionf().rotationXYZ(rx * DEG_TO_RAD, ry * DEG_TO_RAD, rz * DEG_TO_RAD);
            this.leftQuat = new Quaternionf().rotationXYZ(rx * DEG_TO_RAD, -ry * DEG_TO_RAD, -rz * DEG_TO_RAD);
        } else {
            this.rightQuat = null;
            this.leftQuat = null;
        }

        if (this.uniformPositiveScale) {
            this.rightMat = buildMatrix(this.tx, this.ty, this.tz, this.rightQuat, this.sx, this.sy, this.sz);
            this.leftMat = buildMatrix(-this.tx, this.ty, this.tz, this.leftQuat, this.sx, this.sy, this.sz);
            if (this.hasRotation) {
                this.rightNorm = new Matrix3f().rotate(this.rightQuat);
                this.leftNorm = new Matrix3f().rotate(this.leftQuat);
            } else {
                this.rightNorm = null;
                this.leftNorm = null;
            }
        } else {
            this.rightMat = null;
            this.leftMat = null;
            this.rightNorm = null;
            this.leftNorm = null;
        }
    }

    private static Matrix4f buildMatrix(
            float tx, float ty, float tz, Quaternionf q, float sx, float sy, float sz
    ) {
        Matrix4f m = new Matrix4f();
        if (tx != 0.0F || ty != 0.0F || tz != 0.0F) {
            m.translate(tx, ty, tz);
        }
        if (q != null) {
            m.rotate(q);
        }
        if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
            m.scale(sx, sy, sz);
        }
        m.translate(-0.5F, -0.5F, -0.5F);
        return m;
    }
}
