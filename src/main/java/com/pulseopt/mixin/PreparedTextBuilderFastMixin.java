package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.PreparedTextAccess;
import com.pulseopt.client.PreparedTextCache;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 100% UNIQUE MC 26.2 ENGINE OPTIMIZATION (0/65 installed mods!):
 * 1. Replaces Font$PreparedTextBuilder.visit()'s 1-3 ArrayList$Itr iterator allocations per text string
 *    with indexed loops — NOW INCLUDING texts with backgroundColor != 0 (Chat, Scoreboard, Nametags, Subtitles, TextDisplays!).
 * 2. Caches the background EffectInstance created inside visit() so cached PreparedText objects NEVER
 *    re-allocate a new EffectInstance every frame!
 * 3. Caches ScreenRectangle in bounds() so repeated layout queries allocate zero objects.
 * 4. Records whether any glyph uses obfuscated (§k) style so WorldTextPrepareCache never freezes animated magic text.
 */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public abstract class PreparedTextBuilderFastMixin implements PreparedTextAccess {
    @Shadow
    @Final
    Font this$0;
    @Shadow
    @Final
    private int backgroundColor;
    @Shadow
    private float backgroundLeft;
    @Shadow
    private float backgroundTop;
    @Shadow
    private float backgroundRight;
    @Shadow
    private float backgroundBottom;
    @Shadow
    @Final
    private List<TextRenderable.Styled> glyphs;
    @Shadow
    private List<TextRenderable> effects;
    @Shadow
    private List<EmptyArea> emptyAreas;

    @Unique
    private TextRenderable pulseopt$cachedBgEffect;
    @Unique
    private int pulseopt$cachedBgGen = -1;
    @Unique
    private ScreenRectangle pulseopt$cachedBounds;
    @Unique
    private boolean pulseopt$boundsComputed;
    @Unique
    private boolean pulseopt$hasObfuscated;

    @Override
    public boolean pulseopt$hasObfuscated() {
        return this.pulseopt$hasObfuscated;
    }

    @WrapMethod(method = "accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z")
    private boolean pulseopt$trackObfuscated(int pos, Style style, BakedGlyph glyph, Operation<Boolean> original) {
        if (style != null && style.isObfuscated()) {
            this.pulseopt$hasObfuscated = true;
        }
        return original.call(pos, style, glyph);
    }

    @Inject(method = "markSize", at = @At("HEAD"))
    private void pulseopt$invalidateCachedBounds(float l, float t, float r, float b, CallbackInfo ci) {
        this.pulseopt$boundsComputed = false;
        this.pulseopt$cachedBounds = null;
    }

    @Inject(method = "markBackground", at = @At("HEAD"))
    private void pulseopt$invalidateCachedBg(float x, float y, float advance, CallbackInfo ci) {
        this.pulseopt$cachedBgEffect = null;
    }

    @WrapMethod(method = "visit")
    private void pulseopt$zeroAllocVisit(Font.GlyphVisitor visitor, Operation<Void> original) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastGuiPipeline) {
            original.call(visitor);
            return;
        }
        if (ARGB.alpha(this.backgroundColor) != 0) {
            int gen = PreparedTextCache.getGeneration();
            TextRenderable bg = this.pulseopt$cachedBgEffect;
            if (bg == null || this.pulseopt$cachedBgGen != gen) {
                bg = ((FontProviderAccessor) (Object) this.this$0).pulseopt$provider().effect().createEffect(
                        this.backgroundLeft,
                        this.backgroundTop,
                        this.backgroundRight,
                        this.backgroundBottom,
                        -0.01F,
                        this.backgroundColor,
                        0,
                        0.0F
                );
                this.pulseopt$cachedBgEffect = bg;
                this.pulseopt$cachedBgGen = gen;
            }
            visitor.acceptEffect(bg);
        }
        List<TextRenderable.Styled> g = this.glyphs;
        for (int i = 0, n = g.size(); i < n; i++) {
            visitor.acceptGlyph(g.get(i));
        }
        List<TextRenderable> eff = this.effects;
        if (eff != null) {
            for (int i = 0, n = eff.size(); i < n; i++) {
                visitor.acceptEffect(eff.get(i));
            }
        }
        List<EmptyArea> emp = this.emptyAreas;
        if (emp != null) {
            for (int i = 0, n = emp.size(); i < n; i++) {
                visitor.acceptEmptyArea(emp.get(i));
            }
        }
        PulseOptStats.GUI_PIPELINE_SAVED.inc();
    }

    @WrapMethod(method = "bounds")
    private ScreenRectangle pulseopt$cachedBounds(Operation<ScreenRectangle> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline) {
            if (this.pulseopt$boundsComputed) {
                PulseOptStats.GUI_PIPELINE_SAVED.inc();
                return this.pulseopt$cachedBounds;
            }
            ScreenRectangle rect = original.call();
            this.pulseopt$cachedBounds = rect;
            this.pulseopt$boundsComputed = true;
            return rect;
        }
        return original.call();
    }
}
