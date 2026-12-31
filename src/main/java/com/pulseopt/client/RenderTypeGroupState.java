package com.pulseopt.client;

/**
 * Render-thread handoff flag set at the tail of RenderTypeFeatureRenderer$Group.<init>
 * so ModelFeatureRendererFastMixin knows whether the active Group allows reordering
 * (automatically respecting ImmediatelyFast's forceReorderability modifier!).
 */
public final class RenderTypeGroupState {
    public static boolean lastCreatedCanReorder = false;

    private RenderTypeGroupState() {
    }
}
