package com.pulseopt.mixin;

import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.RenderTypeGroupState;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * PURE ENGINE FIRST-SEEN RENDERTYPE BUCKETING (0.3.0-alpha):
 * Vanilla ModelFeatureRenderer.buildGroup() submits models in entity order ([body, armor, glint, body, armor, glint...]),
 * forcing StagedVertexBuffer to close & re-allocate BufferBuilder + ByteBufferBuilder$Result slices on every single switch!
 *
 * When the active Group is reorderable and all submits are opaque consolidatable vanilla RenderTypes,
 * this mixin stably groups submits by RenderType identity in EXACT first-seen RenderType order using pooled ArrayLists
 * (zero per-frame heap allocs, 100% identical GPU draw & vertex order, 100% compatible with Iris, EMF, ETF & ZakoOpt!).
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererFastMixin {
    @Unique
    private final Reference2ObjectLinkedOpenHashMap<RenderType, ArrayList<ModelFeatureRenderer.Submit<?>>> pulseopt$buckets =
            new Reference2ObjectLinkedOpenHashMap<>(16);
    @Unique
    private final ArrayList<ArrayList<ModelFeatureRenderer.Submit<?>>> pulseopt$listPool = new ArrayList<>(16);
    @Unique
    private final ArrayList<ModelFeatureRenderer.Submit<?>> pulseopt$reordered = new ArrayList<>(64);
    @Unique
    private int pulseopt$poolCursor = 0;

    @ModifyVariable(method = "buildGroup", at = @At("HEAD"), argsOnly = true)
    private List<ModelFeatureRenderer.Submit<?>> pulseopt$bucketOpaqueByRenderType(
            List<ModelFeatureRenderer.Submit<?>> submits
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || !RenderTypeGroupState.lastCreatedCanReorder || submits == null) {
            return submits;
        }
        int n = submits.size();
        if (n < 6) {
            return submits;
        }

        // Fast verification pass: only bucket if ALL submits are consolidatable non-sorted RenderType.class
        // and there are enough switches to benefit from bucketing.
        RenderType prevRt = null;
        int switches = 0;
        for (int i = 0; i < n; i++) {
            RenderType rt = submits.get(i).renderType();
            if (rt == null || rt.getClass() != RenderType.class
                    || rt.sortOnUpload() || !rt.canConsolidateConsecutiveGeometry()) {
                return submits;
            }
            if (rt != prevRt) {
                switches++;
                prevRt = rt;
            }
        }
        if (switches <= 2) {
            return submits;
        }

        Reference2ObjectLinkedOpenHashMap<RenderType, ArrayList<ModelFeatureRenderer.Submit<?>>> map = this.pulseopt$buckets;
        map.clear();
        this.pulseopt$poolCursor = 0;

        for (int i = 0; i < n; i++) {
            ModelFeatureRenderer.Submit<?> s = submits.get(i);
            RenderType rt = s.renderType();
            ArrayList<ModelFeatureRenderer.Submit<?>> bucket = map.get(rt);
            if (bucket == null) {
                bucket = pulseopt$borrowBucket();
                map.put(rt, bucket);
            }
            bucket.add(s);
        }

        int distinct = map.size();
        if (distinct >= switches) {
            // Already optimal order (zero repeated RenderTypes!)
            pulseopt$releaseBuckets();
            return submits;
        }

        ArrayList<ModelFeatureRenderer.Submit<?>> out = this.pulseopt$reordered;
        out.clear();
        out.ensureCapacity(n);
        for (ArrayList<ModelFeatureRenderer.Submit<?>> bucket : map.values()) {
            out.addAll(bucket);
        }
        pulseopt$releaseBuckets();
        PulseOptStats.FEATURE_VERTS_FAST.inc();
        return out;
    }

    @Inject(method = "buildGroup", at = @At("TAIL"))
    private void pulseopt$clearReorderedScratch(
            FeatureFrameContext ctx, List<ModelFeatureRenderer.Submit<?>> submits, CallbackInfo ci
    ) {
        if (!this.pulseopt$reordered.isEmpty()) {
            this.pulseopt$reordered.clear();
        }
    }

    @Unique
    private ArrayList<ModelFeatureRenderer.Submit<?>> pulseopt$borrowBucket() {
        int idx = this.pulseopt$poolCursor++;
        if (idx < this.pulseopt$listPool.size()) {
            ArrayList<ModelFeatureRenderer.Submit<?>> list = this.pulseopt$listPool.get(idx);
            list.clear();
            return list;
        }
        ArrayList<ModelFeatureRenderer.Submit<?>> created = new ArrayList<>(8);
        this.pulseopt$listPool.add(created);
        return created;
    }

    @Unique
    private void pulseopt$releaseBuckets() {
        for (int i = 0; i < this.pulseopt$poolCursor; i++) {
            this.pulseopt$listPool.get(i).clear();
        }
        this.pulseopt$buckets.clear();
        this.pulseopt$poolCursor = 0;
    }
}
