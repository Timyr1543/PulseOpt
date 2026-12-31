package com.pulseopt.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Read-only accessor for Font.provider so PreparedTextBuilderFastMixin can create and cache
 * background EffectInstance renderables once instead of allocating a new one every frame inside visit().
 */
@Mixin(Font.class)
public interface FontProviderAccessor {
    @Accessor("provider")
    Font.Provider pulseopt$provider();
}
