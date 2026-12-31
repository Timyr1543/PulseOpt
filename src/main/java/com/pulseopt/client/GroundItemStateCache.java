package com.pulseopt.client;

import com.pulseopt.mixin.PatchedComponentMapAccessor;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha TRUE 0-ALLOC 256-Slot Ground Dropped-Item ItemStackRenderState Cache (250ms TTL):
 * - Caches static (!isAnimated()) ItemStackRenderState across dropped ItemEntities & Vault displays.
 * - BUGFIX 0.3.0+: Uses PatchedComponentMapAccessor to compare PatchedDataComponentMap.patch by reference (==)
 *   with ZERO DataComponentPatch allocations on every frame! (Plain unpatched items all share Reference2ObjectMaps.emptyMap()!)
 */
public final class GroundItemStateCache {
    private static final int CAP = 256;
    private static final int MASK = CAP - 1;
    private static final long TTL_MS = 250L;

    private static final Item[] ITEMS = new Item[CAP];
    private static final Object[] PATCH_MAPS = new Object[CAP];
    private static final Level[] LEVELS = new Level[CAP];
    private static final ItemStackRenderState[] STATES = new ItemStackRenderState[CAP];
    private static final long[] TIMES = new long[CAP];
    private static int lastGen = 0;

    private GroundItemStateCache() {
    }

    public static void clearNow() {
        Arrays.fill(ITEMS, null);
        Arrays.fill(PATCH_MAPS, null);
        Arrays.fill(LEVELS, null);
        Arrays.fill(STATES, null);
        Arrays.fill(TIMES, 0L);
        lastGen = PreparedTextCache.getGeneration();
    }

    private static void checkGen() {
        int gen = PreparedTextCache.getGeneration();
        if (lastGen != gen) {
            clearNow();
        }
    }

    public static ItemStackRenderState get(ItemStack stack, Level level) {
        checkGen();
        DataComponentMap comps = stack.getComponents();
        if (!(comps instanceof PatchedDataComponentMap)) {
            return null;
        }
        Reference2ObjectMap<?, ?> patchMap = ((PatchedComponentMapAccessor) comps).pulseopt$getPatchMap();
        Item item = stack.getItem();
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        int idx = mix(System.identityHashCode(item) ^ System.identityHashCode(patchMap)) & MASK;

        ItemStackRenderState s0 = STATES[idx];
        if (s0 != null && ITEMS[idx] == item && PATCH_MAPS[idx] == patchMap && LEVELS[idx] == level
                && (now - TIMES[idx]) < TTL_MS) {
            return s0;
        }
        int idx1 = (idx + 1) & MASK;
        ItemStackRenderState s1 = STATES[idx1];
        if (s1 != null && ITEMS[idx1] == item && PATCH_MAPS[idx1] == patchMap && LEVELS[idx1] == level
                && (now - TIMES[idx1]) < TTL_MS) {
            return s1;
        }
        return null;
    }

    public static void put(ItemStack stack, Level level, ItemStackRenderState state) {
        if (state == null || state.isEmpty() || state.isAnimated()) {
            return;
        }
        DataComponentMap comps = stack.getComponents();
        if (!(comps instanceof PatchedDataComponentMap)) {
            return;
        }
        checkGen();
        stack.getComponentsPatch();
        Reference2ObjectMap<?, ?> patchMap = ((PatchedComponentMapAccessor) comps).pulseopt$getPatchMap();

        Item item = stack.getItem();
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        int idx = mix(System.identityHashCode(item) ^ System.identityHashCode(patchMap)) & MASK;
        int slot = (STATES[idx] == null || (ITEMS[idx] == item && PATCH_MAPS[idx] == patchMap) || (now - TIMES[idx]) >= TTL_MS)
                ? idx : ((idx + 1) & MASK);

        ITEMS[slot] = item;
        PATCH_MAPS[slot] = patchMap;
        LEVELS[slot] = level;
        STATES[slot] = state;
        TIMES[slot] = now;
    }

    private static int mix(int h) {
        h ^= (h >>> 16);
        h *= 0x85EBCA6B;
        h ^= (h >>> 13);
        return h;
    }
}
