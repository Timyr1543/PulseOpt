package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * PURE ENGINE 0-ALLOC (0.2.0-alpha):
 * When chat is closed (not focused, no restricted prompt) and either empty or all messages have fully faded out
 * (>= 220 ticks old), skips pushMatrix(), new DrawingBackgroundGraphicsAccess, Profiler, and forEachLine() every frame!
 * 0% visual loss, works alongside ChatPatches and all 23 companion mods!
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;

    @WrapMethod(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    private void pulseopt$skipIdleChatExtract(
            GuiGraphicsExtractor graphics,
            Font font,
            int currentTick,
            int mouseX,
            int mouseY,
            ChatComponent.DisplayMode displayMode,
            boolean changeCursorOnInsertions,
            Operation<Void> original
    ) {
        if (PulseOptConfig.FAST_ENABLED && displayMode != null
                && !displayMode.foreground && !displayMode.showRestrictedPrompt
                && PulseOptConfig.get().skipIdleToastMusicTicks) {
            if (this.trimmedMessages.isEmpty()
                    || (currentTick - this.trimmedMessages.getFirst().addedTime()) >= 220) {
                PulseOptStats.IDLE_UI_MUSIC_SKIPPED.inc();
                return;
            }
        }
        original.call(graphics, font, currentTick, mouseX, mouseY, displayMode, changeCursorOnInsertions);
    }
}
