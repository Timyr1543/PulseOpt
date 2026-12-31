package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CompositeModel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 ITEM MODEL OPTIMIZATION (0/64 installed mods!):
 * Replaces List.iterator() allocation inside CompositeModel.update() with a zero-allocation indexed loop.
 */
@Mixin(CompositeModel.class)
public abstract class CompositeModelFastMixin {
    @Shadow
    @Final
    private List<ItemModel> models;

    @WrapMethod(method = "update")
    private void pulseopt$zeroAllocCompositeUpdate(
            ItemStackRenderState renderState,
            ItemStack stack,
            ItemModelResolver resolver,
            ItemDisplayContext displayContext,
            ClientLevel level,
            ItemOwner owner,
            int seed,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline) {
            original.call(renderState, stack, resolver, displayContext, level, owner, seed);
            return;
        }
        renderState.appendModelIdentityElement(this);
        List<ItemModel> list = this.models;
        int n = list.size();
        renderState.ensureCapacity(n);
        for (int i = 0; i < n; i++) {
            list.get(i).update(renderState, stack, resolver, displayContext, level, owner, seed);
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }
}
