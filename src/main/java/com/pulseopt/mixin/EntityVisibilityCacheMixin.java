package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * SERVER & CLIENT ZERO-ALLOC FAST PATH (0.3.0-alpha):
 * 1. Instant 2ns fast-path for LivingEntity.getVisibilityPercent(null) when not sneaking & not invisible.
 * 2. Same-tick cache when multiple mobs query visibility of the same non-null lookingEntity in one tick.
 * 3. Unrolled zero-alloc LivingEntity.getArmorCoverPercentage() (eliminates EquipmentSlotGroup.ARMOR.iterator()).
 */
@Mixin(LivingEntity.class)
public abstract class EntityVisibilityCacheMixin {
    @Unique
    private long pulseopt$visTick = Long.MIN_VALUE;
    @Unique
    private Entity pulseopt$visLooker = null;
    @Unique
    private double pulseopt$visValue = 1.0;

    @WrapMethod(method = "getArmorCoverPercentage")
    private float pulseopt$unrolledArmorCoverPercentage(Operation<Float> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call();
        }
        LivingEntity self = (LivingEntity) (Object) this;
        int filled = 0;
        if (!self.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) filled++;
        if (!self.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) filled++;
        if (!self.getItemBySlot(EquipmentSlot.LEGS).isEmpty()) filled++;
        if (!self.getItemBySlot(EquipmentSlot.FEET).isEmpty()) filled++;
        return filled * 0.25F;
    }

    @WrapMethod(method = "getVisibilityPercent")
    private double pulseopt$fastVisibilityPercent(Entity lookingEntity, Operation<Double> original) {
        if (!PulseOptConfig.FAST_ENABLED) {
            return original.call(lookingEntity);
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (lookingEntity == null && !self.isDiscrete() && !self.isInvisible()) {
            PulseOptStats.SENSING_LOS_CACHED.inc();
            return 1.0;
        }
        long tick = self.level().getGameTime();
        if (tick == this.pulseopt$visTick && lookingEntity == this.pulseopt$visLooker) {
            PulseOptStats.SENSING_LOS_CACHED.inc();
            return this.pulseopt$visValue;
        }
        double computed = original.call(lookingEntity);
        this.pulseopt$visTick = tick;
        this.pulseopt$visLooker = lookingEntity;
        this.pulseopt$visValue = computed;
        return computed;
    }
}
