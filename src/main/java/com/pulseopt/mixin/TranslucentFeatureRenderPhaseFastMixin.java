package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatList;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.feature.phase.TranslucentFeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.TranslucentSubmit;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 FEATURE PIPELINE OPTIMIZATION (0/65 installed mods!):
 * Vanilla TranslucentFeatureRenderPhase.sortInto() unconditionally allocates a fresh int[n] array +
 * capturing IntComparator lambda and runs IntArrays.unstableSort() with virtual FloatList.getFloat() calls
 * on EVERY frame (even when n == 1 or n == 2 or already descending!).
 *
 * Fast-paths n == 1 and n == 2 with 0 allocations, reuses a persistent int[] buffer, reads FloatArrayList.elements()
 * directly (0 virtual calls), skips sorting in O(n) when already descending, and runs zero-alloc insertion/quicksort!
 */
@Mixin(TranslucentFeatureRenderPhase.class)
public abstract class TranslucentFeatureRenderPhaseFastMixin {
    @Shadow
    @Final
    private List<TranslucentSubmit> submits;

    @Shadow
    @Final
    private FloatList distances;

    @Unique
    private int[] pulseopt$indices = new int[32];

    @WrapMethod(method = "sortInto")
    private void pulseopt$zeroAllocSortInto(FeatureRenderPhase.Output output, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(output);
            return;
        }
        List<TranslucentSubmit> list = this.submits;
        int n = list.size();
        if (n == 0) {
            return;
        }
        FloatList distList = this.distances;
        if (n == 1) {
            output.accept(list.get(0), true);
            list.clear();
            distList.clear();
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        if (n == 2) {
            float d0 = distList.getFloat(0);
            float d1 = distList.getFloat(1);
            if (Float.compare(d1, d0) <= 0) {
                output.accept(list.get(0), true);
                output.accept(list.get(1), true);
            } else {
                output.accept(list.get(1), true);
                output.accept(list.get(0), true);
            }
            list.clear();
            distList.clear();
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            return;
        }
        if (!(distList instanceof FloatArrayList fal)) {
            original.call(output);
            return;
        }

        int[] idx = this.pulseopt$indices;
        if (idx.length < n) {
            int newCap = idx.length;
            while (newCap < n) {
                newCap <<= 1;
            }
            idx = new int[newCap];
            this.pulseopt$indices = idx;
        }

        float[] dists = fal.elements();
        boolean sorted = true;
        idx[0] = 0;
        float prev = dists[0];
        if (Float.isNaN(prev)) {
            sorted = false;
        }
        for (int i = 1; i < n; i++) {
            idx[i] = i;
            float cur = dists[i];
            if (sorted && (cur > prev || Float.isNaN(cur))) {
                sorted = false;
            }
            prev = cur;
        }

        if (!sorted) {
            if (n <= 24) {
                pulseopt$insertionSortDesc(idx, dists, 0, n - 1);
            } else {
                pulseopt$quickSortDesc(idx, dists, 0, n - 1);
            }
        }

        for (int i = 0; i < n; i++) {
            output.accept(list.get(idx[i]), true);
        }
        list.clear();
        distList.clear();
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }

    @Unique
    private static void pulseopt$insertionSortDesc(int[] idx, float[] dists, int lo, int hi) {
        for (int i = lo + 1; i <= hi; i++) {
            int keyIdx = idx[i];
            float keyDist = dists[keyIdx];
            int j = i - 1;
            while (j >= lo && Float.compare(keyDist, dists[idx[j]]) > 0) {
                idx[j + 1] = idx[j];
                j--;
            }
            idx[j + 1] = keyIdx;
        }
    }

    @Unique
    private static void pulseopt$quickSortDesc(int[] idx, float[] dists, int lo, int hi) {
        while (hi - lo > 16) {
            int mid = (lo + hi) >>> 1;
            float pivot = dists[idx[mid]];
            int i = lo;
            int j = hi;
            while (i <= j) {
                while (Float.compare(dists[idx[i]], pivot) > 0) i++;
                while (Float.compare(dists[idx[j]], pivot) < 0) j--;
                if (i <= j) {
                    int tmp = idx[i];
                    idx[i] = idx[j];
                    idx[j] = tmp;
                    i++;
                    j--;
                }
            }
            if (j - lo < hi - i) {
                if (lo < j) pulseopt$quickSortDesc(idx, dists, lo, j);
                lo = i;
            } else {
                if (i < hi) pulseopt$quickSortDesc(idx, dists, i, hi);
                hi = j;
            }
        }
        if (hi > lo) {
            pulseopt$insertionSortDesc(idx, dists, lo, hi);
        }
    }
}
