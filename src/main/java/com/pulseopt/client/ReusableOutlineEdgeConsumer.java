package com.pulseopt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3f;

/**
 * Reusable zero-allocation Shapes.DoubleLineConsumer for ShapeOutlineFeatureRenderer,
 * eliminating per-frame Vector3f + capturing lambda allocations whenever looking at a block.
 */
public final class ReusableOutlineEdgeConsumer implements Shapes.DoubleLineConsumer {
    private final Vector3f normal = new Vector3f();
    private VertexConsumer consumer;
    private PoseStack.Pose pose;
    private int color;
    private float width;

    public void set(VertexConsumer consumer, PoseStack.Pose pose, int color, float width) {
        this.consumer = consumer;
        this.pose = pose;
        this.color = color;
        this.width = width;
    }

    public void clear() {
        this.consumer = null;
        this.pose = null;
    }

    @Override
    public void consume(double x0, double y0, double z0, double x1, double y1, double z1) {
        Vector3f n = this.normal;
        n.set((float) (x1 - x0), (float) (y1 - y0), (float) (z1 - z0)).normalize();
        VertexConsumer vc = this.consumer;
        PoseStack.Pose p = this.pose;
        int col = this.color;
        float w = this.width;
        vc.addVertex(p, (float) x0, (float) y0, (float) z0).setColor(col).setNormal(p, n).setLineWidth(w);
        vc.addVertex(p, (float) x1, (float) y1, (float) z1).setColor(col).setNormal(p, n).setLineWidth(w);
    }
}
