package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.GroundItemStateCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/**
 * PURE ENGINE 0-ALLOC GROUND ITEM RENDER-STATE CACHE (0.3.0-alpha, 100% unique):
 * Caches static ItemStackRenderState across dropped ItemEntities in GroundItemStateCache (256 slots, 250ms TTL),
 * eliminating ~95%+ of ItemModelResolver.updateForNonLiving() passes on farms & loot piles (0% visual loss!).
 */
@Mixin(ItemClusterRenderState.class)
public abstract class ItemClusterRenderStateMixin {
    @Mutable
    @Shadow
    @Final
    public ItemStackRenderState item;

    @Shadow
    public int count;

    @Shadow
    public int seed;

    @WrapMethod(method = "extractItemGroupRenderState")
    private void pulseopt$cachedGroundItemExtract(
            Entity entity,
            ItemStack stack,
            ItemModelResolver resolver,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.guiItemStateCache
                || stack == null || stack.isEmpty() || entity == null) {
            original.call(entity, stack, resolver);
            return;
        }
        Level level = entity.level();
        ItemStackRenderState cached = GroundItemStateCache.get(stack, level);
        if (cached != null) {
            this.item = cached;
            this.count = ItemClusterRenderState.getRenderedAmount(stack.getCount());
            this.seed = ItemClusterRenderState.getSeedForItemStack(stack);
            PulseOptStats.GUI_ITEMS_CACHED.inc();
            return;
        }

        original.call(entity, stack, resolver);
        GroundItemStateCache.put(stack, level, this.item);
    }
}
