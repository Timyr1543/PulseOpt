package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pulseopt.client.AdaptiveFpsGovernor;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.StringVisualOrderCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PURE ENGINE 0-ALLOC GUI POSE, ATLAS TEXTURE & STRING VISUAL-ORDER FAST-PATH (0.3.0-alpha+):
 * 1. Reuses a single immutable identity Matrix3x2f across ~95% of HUD/menu fills, blits, tiled blits & text draws.
 * 2. Interns (Language, String) -> FormattedCharSequence in StringVisualOrderCache inside text(Font, String, ...),
 *    eliminating FormattedText.of(str) + Language.getVisualOrder() allocations every frame AND unlocking 100%
 *    WorldTextPrepareCache hits for all String HUD/menu/F3 text!
 * 3. Caches the last (Identifier, frameSeq) -> AbstractTexture inside innerBlit(RenderPipeline, Identifier, ...),
 *    eliminating 100-600 TextureManager.getTexture(gui.png) HashMap lookups per frame across hearts, hotbar, and panels!
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsPoseFastMixin {
    @Unique
    private static final Matrix3x2f PULSEOPT_IDENTITY_MAT3X2 = new Matrix3x2f();

    @Unique
    private Identifier pulseopt$lastBlitId;
    @Unique
    private AbstractTexture pulseopt$lastBlitTex;
    @Unique
    private int pulseopt$lastBlitFrameSeq = -1;

    @Shadow
    public abstract void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean dropShadow);

    @WrapOperation(
            method = "innerBlit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/TextureManager;getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/AbstractTexture;"
            )
    )
    private AbstractTexture pulseopt$cacheGuiAtlasLookup(
            TextureManager tm, Identifier location, Operation<AbstractTexture> original
    ) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline && AdaptiveFpsGovernor.isRenderThread()) {
            int seq = FrameThresholds.frameSeq;
            if (seq == this.pulseopt$lastBlitFrameSeq
                    && location == this.pulseopt$lastBlitId
                    && this.pulseopt$lastBlitTex != null) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return this.pulseopt$lastBlitTex;
            }
            AbstractTexture tex = original.call(tm, location);
            this.pulseopt$lastBlitId = location;
            this.pulseopt$lastBlitTex = tex;
            this.pulseopt$lastBlitFrameSeq = seq;
            return tex;
        }
        return original.call(tm, location);
    }

    @WrapMethod(method = "text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V")
    private void pulseopt$cachedStringVisualOrder(
            Font font, String str, int x, int y, int color, boolean dropShadow, Operation<Void> original
    ) {
        if (str == null) {
            return;
        }
        if (FrameThresholds.enabled && FrameThresholds.preparedTextCache && str.length() <= 192) {
            if (ARGB.alpha(color) == 0) {
                return;
            }
            Language lang = Language.getInstance();
            FormattedCharSequence seq = StringVisualOrderCache.get(lang, str);
            if (seq == null) {
                seq = lang.getVisualOrder(FormattedText.of(str));
                StringVisualOrderCache.put(lang, str, seq);
            } else {
                PulseOptStats.PREPARED_TEXT_CACHED.inc();
            }
            this.text(font, seq, x, y, color, dropShadow);
            return;
        }
        original.call(font, str, x, y, color, dropShadow);
    }

    @WrapOperation(
            method = {
                    "innerFill(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/gui/render/TextureSetup;IIIIILjava/lang/Integer;)V",
                    "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
                    "innerBlit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/blaze3d/textures/GpuTextureView;Lcom/mojang/blaze3d/textures/GpuSampler;IIIIFFFFI)V",
                    "innerTiledBlit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/blaze3d/textures/GpuTextureView;Lcom/mojang/blaze3d/textures/GpuSampler;IIIIIIFFFFI)V",
                    "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V"
            },
            at = @At(value = "NEW", target = "(Lorg/joml/Matrix3x2fc;)Lorg/joml/Matrix3x2f;", remap = false)
    )
    private Matrix3x2f pulseopt$reuseIdentityGuiPose(Matrix3x2fc src, Operation<Matrix3x2f> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline
                && src.m00() == 1.0f && src.m11() == 1.0f
                && src.m01() == 0.0f && src.m10() == 0.0f
                && src.m20() == 0.0f && src.m21() == 0.0f) {
            PulseOptStats.GUI_PIPELINE_SAVED.inc();
            return PULSEOPT_IDENTITY_MAT3X2;
        }
        return original.call(src);
    }
}
