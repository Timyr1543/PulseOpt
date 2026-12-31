package com.pulseopt.mixin;

import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Throttles client-side BlockEntity ticking when outside the player's 3D view cone (1/8 rate) or far >24m (1/4 rate).
 * BUGFIX #2: Never throttles removed block entities (allows instant cleanup) or anything within 10 blocks!
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin<T extends BlockEntity> {
    @Shadow
    @Final
    private T blockEntity;

    @Unique
    private int pulseopt$beTick = 0;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleOffScreenClientBlockEntityTick(CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.throttleClientBlockEntityTicks
                || this.blockEntity == null || this.blockEntity.isRemoved()) {
            return;
        }

        Level level = this.blockEntity.getLevel();
        if (level == null || !level.isClientSide() || !AdaptiveFpsGovernor.hasCamera()) {
            return;
        }

        if (this.blockEntity instanceof BeaconBlockEntity) {
            return;
        }

        BlockPos pos = this.blockEntity.getBlockPos();
        if (pos == null) {
            return;
        }

        double dx = (pos.getX() + 0.5) - AdaptiveFpsGovernor.getCamX();
        double dy = (pos.getY() + 0.5) - AdaptiveFpsGovernor.getCamY();
        double dz = (pos.getZ() + 0.5) - AdaptiveFpsGovernor.getCamZ();
        double distSq = dx * dx + dy * dy + dz * dz;

        // Always tick nearby block entities (< 10 blocks) at full 20 TPS
        if (distSq <= 100.0) {
            return;
        }

        int tick = (++this.pulseopt$beTick) + pos.hashCode();

        if (AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, 2.5)) {
            if ((tick & 7) != 0) {
                PulseOptStats.BLOCK_ENTITY_TICKS_SKIPPED.inc();
                ci.cancel();
            }
            return;
        }

        if (distSq > 576.0 && (tick & 3) != 0) {
            PulseOptStats.BLOCK_ENTITY_TICKS_SKIPPED.inc();
            ci.cancel();
        }
    }
}
