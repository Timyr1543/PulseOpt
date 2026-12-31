package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.client.FrameThresholds;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Deque;

/**
 * 100% UNIQUE MC 26.2 GUI PIPELINE OPTIMIZATION (0/64 installed mods!):
 * GuiGraphicsExtractor$ScissorStack.peek() is called for EVERY SINGLE GUI element (fill, blit, sprite,
 * tiledBlit, item, text — hundreds of times per frame!), dispatching through Deque.peekLast() on ArrayDeque.
 * Caches the current top ScreenRectangle in a direct field kept in sync on push()/pop() -> 1-instruction load!
 */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$ScissorStack")
public abstract class GuiScissorStackFastMixin {
    @Shadow
    @Final
    private Deque<ScreenRectangle> stack;

    @Unique
    private ScreenRectangle pulseopt$top;

    @Inject(method = "push", at = @At("TAIL"))
    private void pulseopt$syncTopOnPush(ScreenRectangle rect, CallbackInfo ci) {
        this.pulseopt$top = this.stack.peekLast();
    }

    @Inject(method = "pop", at = @At("TAIL"))
    private void pulseopt$syncTopOnPop(CallbackInfo ci) {
        this.pulseopt$top = this.stack.peekLast();
    }

    @WrapMethod(method = "peek")
    private ScreenRectangle pulseopt$fastDirectPeek(Operation<ScreenRectangle> original) {
        if (FrameThresholds.enabled && FrameThresholds.fastGuiPipeline) {
            return this.pulseopt$top;
        }
        return original.call();
    }
}
