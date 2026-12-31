package com.pulseopt.mixin;

import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.PatchedDataComponentMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Optional;

/**
 * Read-only accessor for PatchedDataComponentMap.patch so GuiItemStateCache and GroundItemStateCache
 * can verify component immutability in 1 pointer comparison (==) with ZERO DataComponentPatch allocations!
 * Because put() triggers asPatch() once (setting copyOnWrite = true), any subsequent component edit
 * calls ensureMapOwnership() and replaces `patch` with a brand-new Reference2ObjectArrayMap reference!
 */
@Mixin(PatchedDataComponentMap.class)
public interface PatchedComponentMapAccessor {
    @Accessor("patch")
    Reference2ObjectMap<DataComponentType<?>, Optional<?>> pulseopt$getPatchMap();
}
