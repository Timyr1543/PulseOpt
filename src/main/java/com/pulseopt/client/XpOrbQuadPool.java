package com.pulseopt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Arrays;

/**
 * Frame-pooled zero-allocation ExperienceOrb quad renderer with precomputed UV tables and
 * single pre-transformed normal (eliminates 48-byte capturing lambda + 4x normal transforms per orb per frame!).
 */
public final class XpOrbQuadPool {
    private static final int INITIAL_CAP = 64;
    private static final int MAX_POOL = 2048;

    private static final float[] U0 = new float[11];
    private static final float[] U1 = new float[11];
    private static final float[] V0 = new float[11];
    private static final float[] V1 = new float[11];

    static {
        for (int icon = 0; icon < 11; icon++) {
            int col = icon % 4;
            int row = icon / 4;
            U0[icon] = (col * 16) / 64.0F;
            U1[icon] = (col * 16 + 16) / 64.0F;
            V0[icon] = (row * 16) / 64.0F;
            V1[icon] = (row * 16 + 16) / 64.0F;
        }
    }

    private static XpOrbQuad[] pool = new XpOrbQuad[INITIAL_CAP];
    private static int used = 0;
    private static int lastFrameSeq = -1;

    private XpOrbQuadPool() {
    }

    public static SubmitNodeCollector.CustomGeometryRenderer acquire(int r, int b, int icon, int lightCoords) {
        int seq = FrameThresholds.frameSeq;
        if (lastFrameSeq != seq) {
            lastFrameSeq = seq;
            used = 0;
        }
        XpOrbQuad quad;
        int idx = used;
        if (idx < MAX_POOL) {
            used = idx + 1;
            if (idx >= pool.length) {
                int nextCap = Math.min(MAX_POOL, pool.length << 1);
                pool = Arrays.copyOf(pool, nextCap);
            }
            quad = pool[idx];
            if (quad == null) {
                quad = new XpOrbQuad();
                pool[idx] = quad;
            }
        } else {
            quad = new XpOrbQuad();
        }
        quad.set(r, b, icon, lightCoords);
        return quad;
    }

    public static void clearNow() {
        used = 0;
        lastFrameSeq = -1;
        if (pool.length > INITIAL_CAP) {
            pool = new XpOrbQuad[INITIAL_CAP];
        } else {
            Arrays.fill(pool, null);
        }
    }

    private static final class XpOrbQuad implements SubmitNodeCollector.CustomGeometryRenderer {
        private int r;
        private int b;
        private float u0;
        private float u1;
        private float v0;
        private float v1;
        private int light;

        void set(int r, int b, int icon, int light) {
            this.r = r;
            this.b = b;
            this.light = light;
            if (icon >= 0 && icon < 11) {
                this.u0 = U0[icon];
                this.u1 = U1[icon];
                this.v0 = V0[icon];
                this.v1 = V1[icon];
            } else {
                this.u0 = (icon % 4 * 16) / 64.0F;
                this.u1 = (icon % 4 * 16 + 16) / 64.0F;
                this.v0 = (icon / 4 * 16) / 64.0F;
                this.v1 = (icon / 4 * 16 + 16) / 64.0F;
            }
        }

        @Override
        public void render(PoseStack.Pose pose, VertexConsumer vc) {
            Matrix4f m = pose.pose();
            Matrix3f n = pose.normal();
            // Normal for (0, 1, 0) is simply column 1 of normal matrix!
            float nx = n.m10();
            float ny = n.m11();
            float nz = n.m12();

            float m00 = m.m00();
            float m10 = m.m10();
            float m30 = m.m30();
            float m01 = m.m01();
            float m11 = m.m11();
            float m31 = m.m31();
            float m02 = m.m02();
            float m12 = m.m12();
            float m32 = m.m32();

            int red = this.r;
            int blue = this.b;
            int lm = this.light;
            float lu0 = this.u0;
            float lu1 = this.u1;
            float lv0 = this.v0;
            float lv1 = this.v1;

            // Vertex 0: (-0.5, -0.25, 0) -> (u0, v1)
            vc.addVertex(-0.5F * m00 - 0.25F * m10 + m30, -0.5F * m01 - 0.25F * m11 + m31, -0.5F * m02 - 0.25F * m12 + m32)
                    .setColor(red, 255, blue, 128).setUv(lu0, lv1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lm).setNormal(nx, ny, nz);
            // Vertex 1: (0.5, -0.25, 0) -> (u1, v1)
            vc.addVertex(0.5F * m00 - 0.25F * m10 + m30, 0.5F * m01 - 0.25F * m11 + m31, 0.5F * m02 - 0.25F * m12 + m32)
                    .setColor(red, 255, blue, 128).setUv(lu1, lv1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lm).setNormal(nx, ny, nz);
            // Vertex 2: (0.5, 0.75, 0) -> (u1, v0)
            vc.addVertex(0.5F * m00 + 0.75F * m10 + m30, 0.5F * m01 + 0.75F * m11 + m31, 0.5F * m02 + 0.75F * m12 + m32)
                    .setColor(red, 255, blue, 128).setUv(lu1, lv0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lm).setNormal(nx, ny, nz);
            // Vertex 3: (-0.5, 0.75, 0) -> (u0, v0)
            vc.addVertex(-0.5F * m00 + 0.75F * m10 + m30, -0.5F * m01 + 0.75F * m11 + m31, -0.5F * m02 + 0.75F * m12 + m32)
                    .setColor(red, 255, blue, 128).setUv(lu0, lv0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lm).setNormal(nx, ny, nz);
        }
    }
}
