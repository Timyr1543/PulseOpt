package com.pulseopt.mixin;

import com.mojang.blaze3d.opengl.VertexArrayCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Direct zero-overhead accessor for package-private VertexArrayCache$VertexArray.id.
 */
@Mixin(VertexArrayCache.VertexArray.class)
public interface VertexArrayAccessor {
    @Accessor("id")
    int pulseopt$getId();
}
