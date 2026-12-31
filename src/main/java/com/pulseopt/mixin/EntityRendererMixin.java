package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pulseopt.client.EntityShadowCache;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.LightCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PURE ENGINE 0-ALLOC / 0-BOXING (0.2.0-alpha):
 * All hot hooks use MixinExtras @WrapMethod -> ZERO LocalBooleanRef, ZERO CallbackInfoReturnable,
 * ZERO Integer.valueOf() / Float.valueOf() boxing on cache hits or fast-path culls!
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Shadow
    protected abstract float getShadowRadius(S renderState);

    @WrapMethod(method = "getPackedLightCoords")
    private int pulseopt$cachedEntityLight(T entity, float partialTick, Operation<Integer> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.entityLightCache || entity == null) {
            return original.call(entity, partialTick);
        }
        long key = (((long) entity.getId()) << 32) ^ entity.blockPosition().asLong();
        int cached = LightCache.getEntityLight(key);
        if (cached != LightCache.MISS) {
            PulseOptStats.ENTITY_LIGHTS_CACHED.inc();
            return cached;
        }
        int computed = original.call(entity, partialTick);
        LightCache.putEntityLight(key, computed);
        return computed;
    }

    @WrapMethod(method = "shouldShowName")
    private boolean pulseopt$cullDistantNametags(T entity, double distanceToCameraSq, Operation<Boolean> original) {
        if (FrameThresholds.enabled && FrameThresholds.nametagCulling
                && distanceToCameraSq > FrameThresholds.nametagDistSq) {
            PulseOptStats.NAMETAGS_CULLED.inc();
            return false;
        }
        return original.call(entity, distanceToCameraSq);
    }

    @WrapMethod(method = "getShadowRadius")
    private float pulseopt$cullShadows(S renderState, Operation<Float> original) {
        if (FrameThresholds.enabled && FrameThresholds.shadowCulling && renderState != null) {
            if (FrameThresholds.shadowCullAll) {
                PulseOptStats.SHADOWS_CULLED.inc();
                return 0.0F;
            }
            if (FrameThresholds.cullMinorShadows
                    && (renderState.entityType == EntityTypes.ITEM || renderState.entityType == EntityTypes.EXPERIENCE_ORB)) {
                PulseOptStats.SHADOWS_CULLED.inc();
                return 0.0F;
            }
            if (renderState.distanceToCameraSq > FrameThresholds.shadowDistSq) {
                PulseOptStats.SHADOWS_CULLED.inc();
                return 0.0F;
            }
        }
        return original.call(renderState);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void pulseopt$cullDistantFireOverlay(T entity, S renderState, float partialTick, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantFire
                || renderState == null || !renderState.displayFireAnimation) {
            return;
        }
        if (FrameThresholds.fireCullAll || renderState.distanceToCameraSq > FrameThresholds.fireDistSq) {
            renderState.displayFireAnimation = false;
            PulseOptStats.FIRE_OVERLAYS_CULLED.inc();
        }
    }

    @Inject(
            method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void pulseopt$skipEmptyNameDisplayPushPop(
            S renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState,
            int yOffset,
            CallbackInfo ci
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastFeaturePipeline
                && (renderState == null || (renderState.nameTag == null && renderState.scoreText == null))) {
            PulseOptStats.FEATURE_VERTS_FAST.inc();
            ci.cancel();
        }
    }

    @WrapMethod(method = "extractShadow")
    private void pulseopt$cachedEntityShadow(S renderState, Minecraft mc, Level level, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.entityShadowCache || renderState == null || mc == null
                || renderState.isInvisible || renderState.distanceToCameraSq >= 256.0
                || !FrameThresholds.entityShadowsEnabled) {
            original.call(renderState, mc, level);
            return;
        }
        float radius = Math.min(this.getShadowRadius(renderState), 32.0F);
        if (radius <= 0.0F) {
            renderState.shadowPieces.clear();
            renderState.shadowRadius = 0.0F;
            return;
        }
        long key = EntityShadowCache.makeKey(renderState.x, renderState.y, renderState.z, radius, renderState.distanceToCameraSq);
        EntityRenderState.ShadowPiece[] cached = EntityShadowCache.get(key);
        if (cached != null) {
            renderState.shadowPieces.clear();
            renderState.shadowRadius = radius;
            for (int i = 0; i < cached.length; i++) {
                renderState.shadowPieces.add(cached[i]);
            }
            PulseOptStats.SHADOWS_CACHED.inc();
            return;
        }

        original.call(renderState, mc, level);

        if (renderState.shadowRadius > 0.0F) {
            EntityRenderState.ShadowPiece[] snapshot = renderState.shadowPieces.isEmpty()
                    ? EntityShadowCache.EMPTY_ARRAY
                    : renderState.shadowPieces.toArray(EntityShadowCache.EMPTY_ARRAY);
            EntityShadowCache.put(key, snapshot);
        }
    }
}
