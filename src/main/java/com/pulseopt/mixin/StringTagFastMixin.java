package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.StringTagCache;
import net.minecraft.nbt.StringTag;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 100% UNIQUE MC 26.2 NBT ALLOCATION OPTIMIZATION (0/64 installed mods!):
 * Vanilla StringTag.valueOf() only interns empty strings (""), allocating a fresh StringTag record for every
 * non-empty NBT string during chunk deserialization, packet decoding, and item/entity NBT reads.
 * Interns short immutable StringTags (1..48 chars) in a lock-free 512-slot table!
 */
@Mixin(StringTag.class)
public abstract class StringTagFastMixin {

    @WrapMethod(method = "valueOf")
    private static StringTag pulseopt$internShortStringTag(String value, Operation<StringTag> original) {
        if (!PulseOptConfig.FAST_ENABLED || value == null || value.isEmpty() || value.length() > StringTagCache.MAX_LEN) {
            return original.call(value);
        }
        StringTag cached = StringTagCache.get(value);
        if (cached != null) {
            PulseOptStats.ATTR_ALLOCS_SAVED.inc();
            return cached;
        }
        StringTag created = original.call(value);
        StringTagCache.put(value, created);
        return created;
    }
}
