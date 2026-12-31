package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;
import java.util.function.Consumer;

/**
 * PURE ENGINE O(1) SUBMIT NODE STORAGE (0.3.0-alpha):
 * 1. Caches order(0) (99.9% of all submitModel / submitItem / submitShadow / submitNameTag / submitText calls!)
 *    in a direct field, eliminating thousands of Int2ObjectAVLTreeMap.computeIfAbsent() lookups per frame!
 * 2. Replaces drainPhases() Predicate-lambda + Iterator traversal with a zero-alloc indexed loop for the
 *    99%-common single-order(0) case and instant fast-exit when empty!
 */
@Mixin(SubmitNodeStorage.class)
public abstract class SubmitNodeStorageMixin {
    @Shadow
    @Final
    private Int2ObjectAVLTreeMap<SubmitNodeCollection> submitsPerOrder;

    @Unique
    private SubmitNodeCollection pulseopt$orderZero;

    @WrapMethod(method = "order(I)Lnet/minecraft/client/renderer/SubmitNodeCollection;")
    private SubmitNodeCollection pulseopt$fastOrderZero(int order, Operation<SubmitNodeCollection> original) {
        if (order == 0 && FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline) {
            SubmitNodeCollection zero = this.pulseopt$orderZero;
            if (zero != null) {
                PulseOptStats.FEATURE_VERTS_FAST.inc();
                return zero;
            }
            SubmitNodeCollection created = original.call(0);
            this.pulseopt$orderZero = created;
            return created;
        }
        return original.call(order);
    }

    @WrapMethod(method = "drainPhases")
    private void pulseopt$zeroAllocDrainPhases(Consumer<FeatureRenderPhase<?>> consumer, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(consumer);
            this.pulseopt$orderZero = this.submitsPerOrder.get(0);
            return;
        }
        int mapSize = this.submitsPerOrder.size();
        if (mapSize == 0) {
            this.pulseopt$orderZero = null;
            return;
        }
        if (mapSize == 1 && this.pulseopt$orderZero != null) {
            List<FeatureRenderPhase<?>> phases = this.pulseopt$orderZero.allPhases();
            boolean allEmpty = true;
            for (int i = 0, n = phases.size(); i < n; i++) {
                FeatureRenderPhase<?> phase = phases.get(i);
                if (!phase.isEmpty()) {
                    consumer.accept(phase);
                    allEmpty = false;
                }
            }
            if (allEmpty) {
                this.submitsPerOrder.clear();
                this.pulseopt$orderZero = null;
            }
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        original.call(consumer);
        this.pulseopt$orderZero = this.submitsPerOrder.get(0);
    }
}
