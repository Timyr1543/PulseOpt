package com.pulseopt.client;

import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

import java.util.List;

/**
 * Zero-reflection accessor bridge implemented by RenderTypeFeatureRendererGroupMixin
 * so RenderTypeFeatureRendererExecuteMixin and ModelFeatureRendererFastMixin can read
 * package-private Group fields cleanly without IllegalAccessError.
 */
public interface RenderTypeGroupAccess {
    boolean pulseopt$canReorder();

    List<StagedVertexBuffer.Draw> pulseopt$draws();

    List<PreparedRenderType> pulseopt$drawRenderTypes();
}
