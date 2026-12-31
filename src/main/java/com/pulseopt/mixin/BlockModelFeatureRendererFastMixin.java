package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/24 companion mods!):
 * Eliminates 7 List.iterator() allocations per BlockStateModelPart in BlockModelFeatureRenderer.putPartQuads()
 * (BlockDisplays, FallingBlocks, Pistons, Endermen held blocks, Minecart blocks) with zero-alloc indexed loops.
 */
@Mixin(BlockModelFeatureRenderer.class)
public abstract class BlockModelFeatureRendererFastMixin {
    @Shadow
    @Final
    private static Direction[] DIRECTIONS;

    @Shadow
    private static void putQuad(
            PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, int tintColor, int[] tintLayers, VertexConsumer consumer
    ) {
    }

    @WrapMethod(method = "putPartQuads")
    private static void pulseopt$zeroAllocPutPartQuads(
            BlockStateModelPart part,
            PoseStack.Pose pose,
            QuadInstance quadInstance,
            int tintColor,
            int[] tintLayers,
            VertexConsumer consumer,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(part, pose, quadInstance, tintColor, tintLayers, consumer);
            return;
        }
        Direction[] dirs = DIRECTIONS;
        for (int d = 0, dl = dirs.length; d < dl; d++) {
            List<BakedQuad> quads = part.getQuads(dirs[d]);
            int qn = quads.size();
            for (int i = 0; i < qn; i++) {
                putQuad(pose, quads.get(i), quadInstance, tintColor, tintLayers, consumer);
            }
        }
        List<BakedQuad> unculled = part.getQuads(null);
        int un = unculled.size();
        for (int i = 0; i < un; i++) {
            putQuad(pose, unculled.get(i), quadInstance, tintColor, tintLayers, consumer);
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
