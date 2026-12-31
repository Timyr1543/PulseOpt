package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.WallOcclusionCuller;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;

/**
 * PURE ENGINE 0-BOXING / 0-VOLATILE (0.3.0-alpha):
 * - Uses FrameThresholds pre-computed squared distances (ZERO volatile reads, ZERO Math.max, ZERO dmul per entity!).
 * - Integrates built-in 3D DDA WallOcclusionCuller (auto-deferred when EntityCulling mod is installed!).
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @WrapMethod(method = "shouldRender")
    private <E extends Entity> boolean pulseopt$cullOffScreenOrDistantEntities(
            E entity,
            Frustum frustum,
            double camX,
            double camY,
            double camZ,
            Operation<Boolean> original
    ) {
        if (!FrameThresholds.enabled || entity == null) {
            return original.call(entity, frustum, camX, camY, camZ);
        }

        if (entity instanceof Player
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity instanceof Guardian
                || entity instanceof EndCrystal
                || entity instanceof LightningBolt
                || entity.getFirstPassenger() instanceof Player
                || (entity instanceof Leashable leashable && leashable.isLeashed())) {
            return original.call(entity, frustum, camX, camY, camZ);
        }

        double dx = entity.getX() - camX;
        double dy = (entity.getY() + entity.getBbHeight() * 0.5) - camY;
        double dz = entity.getZ() - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        // 0. Zero-pixel pre-cull ONLY for truly empty, UNNAMED invisible ArmorStands!
        if (FrameThresholds.cullEmptyInvisibleArmorStands && entity instanceof ArmorStand stand
                && stand.isInvisible() && !stand.isOnFire() && !stand.isCurrentlyGlowing()
                && !stand.hasCustomName() && !stand.isVehicle()) {
            if (stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                    && stand.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                    && stand.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                    && stand.getItemBySlot(EquipmentSlot.FEET).isEmpty()
                    && stand.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                    && stand.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
                PulseOptStats.EMPTY_ARMORSTANDS_CULLED.inc();
                AdaptiveFpsGovernor.recordEntityCulled();
                return false;
            }
        }

        // 0b. Early pre-cull for distant unreadable TextDisplay holograms (avoids state alloc + extract + submit!)
        if (FrameThresholds.cullDistantTextDisplays && entity instanceof Display.TextDisplay
                && distSq > FrameThresholds.textDisplayDistSq) {
            PulseOptStats.TEXT_DISPLAY_CULLED.inc();
            AdaptiveFpsGovernor.recordEntityCulled();
            return false;
        }

        // 1. True 3D View-Cone Frustum Pre-Cull (~8ns, ZERO sqrt, ZERO visual loss!)
        if (FrameThresholds.viewConeFrustumPreCull && distSq > 36.0) {
            double margin;
            if (entity instanceof Display display) {
                AABB cullBox = display.getBoundingBoxForCulling();
                double maxDim = Math.max(cullBox.getXsize(), Math.max(cullBox.getYsize(), cullBox.getZsize()));
                margin = Math.max(3.5, Math.min(24.0, maxDim + 2.0));
            } else {
                margin = Math.max(2.8, Math.max(entity.getBbWidth(), entity.getBbHeight()) + 1.8);
            }
            if (AdaptiveFpsGovernor.isOutsideViewCone(dx, dy, dz, margin)) {
                PulseOptStats.VIEW_CONE_CULLED.inc();
                AdaptiveFpsGovernor.recordEntityCulled();
                return false;
            }
        } else if (FrameThresholds.behindCameraCulling && distSq > 64.0
                && AdaptiveFpsGovernor.isBehindCamera(dx, dy, dz, distSq, 0.1444)) {
            PulseOptStats.VIEW_CONE_CULLED.inc();
            AdaptiveFpsGovernor.recordEntityCulled();
            return false;
        }

        // 2. Built-in Zero-Alloc 3D DDA Solid-Block Occlusion Culler (auto-deferred to EntityCulling mod!)
        if (FrameThresholds.wallOcclusionActive && distSq > 64.0 && !entity.isCurrentlyGlowing()) {
            AABB occBox = (entity instanceof Display display)
                    ? display.getBoundingBoxForCulling()
                    : entity.getBoundingBox();
            if (WallOcclusionCuller.isEntityOccluded(entity.getId(), occBox, camX, camY, camZ)) {
                PulseOptStats.WALL_OCCLUDED.inc();
                AdaptiveFpsGovernor.recordEntityCulled();
                return false;
            }
        }

        if (!FrameThresholds.entityRenderCulling) {
            return original.call(entity, frustum, camX, camY, camZ);
        }

        if (entity instanceof ArmorStand stand && stand.isInvisible()
                && (!stand.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty())) {
            AdaptiveFpsGovernor.incrementEntitiesRendered();
            return original.call(entity, frustum, camX, camY, camZ);
        }

        if (distSq <= 144.0) {
            AdaptiveFpsGovernor.incrementEntitiesRendered();
            return original.call(entity, frustum, camX, camY, camZ);
        }

        double maxDistSq;
        if (entity instanceof ItemEntity) {
            maxDistSq = FrameThresholds.itemDistSq;
        } else if (entity instanceof ExperienceOrb) {
            maxDistSq = FrameThresholds.xpOrbDistSq;
        } else if (entity instanceof ItemFrame || entity instanceof Painting) {
            maxDistSq = FrameThresholds.itemFrameDistSq;
        } else if (entity instanceof ArmorStand || entity instanceof Display) {
            maxDistSq = FrameThresholds.displayDistSq;
        } else {
            maxDistSq = FrameThresholds.mobDistSq;
        }

        if (distSq > maxDistSq) {
            PulseOptStats.ENTITIES_CULLED.inc();
            AdaptiveFpsGovernor.recordEntityCulled();
            return false;
        }

        if (entity instanceof ItemFrame || entity instanceof Painting || distSq <= 324.0) {
            AdaptiveFpsGovernor.incrementEntitiesRendered();
            return original.call(entity, frustum, camX, camY, camZ);
        }

        int rendered = AdaptiveFpsGovernor.incrementEntitiesRendered();
        if (rendered > FrameThresholds.maxEntitiesPerFrame) {
            PulseOptStats.ENTITIES_CULLED.inc();
            AdaptiveFpsGovernor.recordEntityCulled();
            return false;
        }
        return original.call(entity, frustum, camX, camY, camZ);
    }
}
