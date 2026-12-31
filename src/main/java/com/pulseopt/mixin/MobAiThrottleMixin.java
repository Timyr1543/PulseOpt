package com.pulseopt.mixin;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobAiThrottleMixin {

    @Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
    private void pulseopt$throttleDistantMobAi(ServerLevel level, CallbackInfo ci) {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.distantMobAiThrottling) {
            return;
        }

        int interval = cfg.mobAiThrottleInterval;
        if (interval <= 1) {
            return;
        }

        Mob self = (Mob) (Object) this;
        // Villagers have their own dedicated mixin; BUGFIX v10.0: protect bosses & tamed pets!
        if (self instanceof Villager
                || self instanceof EnderDragon
                || self instanceof WitherBoss
                || self instanceof Warden
                || (self instanceof TamableAnimal tame && tame.isTame())) {
            return;
        }

        if (((self.tickCount + self.getId()) % interval) == 0) {
            return;
        }

        if (self.getTarget() != null || self.isAggressive() || self.hurtTime > 0
                || self.isVehicle() || self.isPassenger()) {
            return;
        }

        if (level.getNearestPlayer(self, cfg.mobAiThrottleDistanceBlocks) == null) {
            PulseOptStats.MOB_AI_TICKS_SKIPPED.inc();
            ci.cancel();
        }
    }
}
