package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.compat.PulseOptMixinPlugin;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC ITEM FEATURE PIPELINE (0.3.0-alpha):
 * 1. Single-pass indexed buildGroup() loop: tracks whether ANY item in the group has enchantment foil
 *    and skips the entire redundant second pass when no items are enchanted (ZERO Iterator alloc!).
 * 2. Caches last RenderType -> VertexConsumer across consecutive quads of the same 3D item inside
 *    prepareMainSubmit() (eliminates 6-30 redundant getVertexBuilder calls per item!).
 * 3. Applies distance enchantment-foil LOD to distant 3D world items (dropped items, held items, item frames)
 *    beyond FrameThresholds.armorGlintDistSq — keeping GUI, first-person hand, and close-up items 100% untouched!
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureRendererMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
    @Shadow
    @Final
    private QuadInstance quadInstance;

    @Shadow
    private void prepareMainSubmit(ItemFeatureRenderer.Submit submit) {
    }

    @Shadow
    private void prepareOutlineSubmit(ItemFeatureRenderer.Submit submit) {
    }

    @Shadow
    private void prepareFoilSubmit(ItemFeatureRenderer.Submit submit) {
    }

    @WrapMethod(method = "buildGroup")
    private void pulseopt$fastItemBuildGroup(
            FeatureFrameContext ctx,
            List<ItemFeatureRenderer.Submit> submits,
            Operation<Void> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline || submits == null) {
            original.call(ctx, submits);
            return;
        }
        int n = submits.size();
        if (n == 0) {
            return;
        }
        boolean anyFoil = false;
        for (int i = 0; i < n; i++) {
            ItemFeatureRenderer.Submit s = submits.get(i);
            if (s.outlineColor() != 0) {
                this.prepareOutlineSubmit(s);
            } else {
                this.prepareMainSubmit(s);
            }
            if (s.foilType() != ItemStackRenderState.FoilType.NONE) {
                anyFoil = true;
            }
        }
        if (anyFoil) {
            for (int i = 0; i < n; i++) {
                ItemFeatureRenderer.Submit s = submits.get(i);
                if (s.foilType() != ItemStackRenderState.FoilType.NONE) {
                    this.prepareFoilSubmit(s);
                }
            }
        }
    }

    @WrapMethod(method = "prepareMainSubmit")
    private void pulseopt$fastItemMainSubmit(ItemFeatureRenderer.Submit submit, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || PulseOptMixinPlugin.hasZakoOpt() || submit == null) {
            original.call(submit);
            return;
        }
        List<BakedQuad> quads = submit.quads();
        int qCount = quads.size();
        if (qCount == 0) {
            return;
        }
        QuadInstance qi = this.quadInstance;
        qi.setLightCoords(submit.lightCoords());
        qi.setOverlayCoords(submit.overlayCoords());
        PoseStack.Pose pose = submit.pose();
        int[] tints = submit.tintLayers();

        RenderType lastRt = null;
        VertexConsumer lastVc = null;
        for (int i = 0; i < qCount; i++) {
            BakedQuad quad = quads.get(i);
            BakedQuad.MaterialInfo info = quad.materialInfo();
            int color = -1;
            if (info.isTinted()) {
                int idx = info.tintIndex();
                if (idx >= 0 && idx < tints.length) {
                    color = tints[idx];
                }
            }
            qi.setColor(color);
            RenderType rt = info.itemRenderType();
            if (rt != lastRt) {
                lastRt = rt;
                lastVc = this.getVertexBuilder(rt);
            }
            lastVc.putBakedQuad(pose, quad, qi);
        }
        PulseOptStats.FEATURE_VERTS_FAST.inc();
    }

    @Inject(method = "prepareFoilSubmit", at = @At("HEAD"), cancellable = true)
    private void pulseopt$cullDistantItemFoil(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        if (!FrameThresholds.enabled || !FrameThresholds.cullDistantArmorGlintTrim || submit == null) {
            return;
        }
        if (submit.foilType() == ItemStackRenderState.FoilType.NONE) {
            ci.cancel();
            return;
        }
        ItemDisplayContext ctx = submit.displayContext();
        if (ctx == ItemDisplayContext.GUI || ctx.firstPerson()) {
            return;
        }
        if (FrameThresholds.armorGlintCullAll || submit.distanceToCameraSq() > FrameThresholds.armorGlintDistSq) {
            PulseOptStats.GLINTS_CULLED.inc();
            ci.cancel();
        }
    }
}
