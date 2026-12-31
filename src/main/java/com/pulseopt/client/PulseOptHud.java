package com.pulseopt.client;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zero-churn 10Hz cached FPS & Single-Batched Frame-Time Sparkline HUD (0.3.0-alpha).
 * Eliminates PulseOpt HUD's own per-frame overhead:
 * - Caches text width, theme, FPS color, and pre-computed sparkline bar arrays at 10Hz (instead of every frame!).
 * - Submits the ENTIRE frame-time sparkline (background + 4 border edges + up to 56 bars) as ONE batched
 *   PulseSparklineRenderState element instead of 61 separate graphics.fill() GuiElementRenderStates!
 * Always displays Benchmark / A/B Compare banner even during A/B OFF phase or when showFpsHud is disabled.
 */
public final class PulseOptHud {
    private static final double[] SPARKLINE_BUF = new double[56];
    private static final int[] BAR_TOPS = new int[56];
    private static final int[] BAR_COLORS = new int[56];
    private static final StringBuilder SB = new StringBuilder(112);

    private static long lastTextUpdateNs = 0L;
    private static String cachedText = "PULSEOPT  -- FPS";
    private static int cachedTextW = 86;
    private static PulseOptTheme cachedTheme = PulseOptTheme.HYPERNOVA;
    private static int cachedFps = 60;
    private static int cachedSamples = 0;
    private static PulseSparklineRenderState cachedSparkline = null;

    private PulseOptHud() {
    }

    public static void reset() {
        cachedSparkline = null;
        lastTextUpdateNs = 0L;
        cachedSamples = 0;
        cachedText = "PULSEOPT  -- FPS";
        cachedTextW = 86;
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        boolean benchActive = AdaptiveFpsGovernor.isBenchmarkRunning();
        if (!FrameThresholds.showFpsHud && !benchActive) {
            return;
        }
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled && !benchActive) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (mc.getDebugOverlay() != null && mc.getDebugOverlay().showDebugScreen()) {
            return;
        }

        int x = 6;
        int nextY = 6;

        if (cfg.enabled && cfg.showFpsHud) {
            long now = System.nanoTime();
            if (now - lastTextUpdateNs >= 100_000_000L) {
                lastTextUpdateNs = now;
                refreshCachedHud(mc, cfg);
            }

            PulseOptTheme theme = cachedTheme;
            int boxW = cachedTextW + 14;
            int boxH = 15;

            int fpsColor = cachedFps >= cfg.targetFps ? theme.secondary : (cachedFps >= 60 ? 0xFFFBBF24 : 0xFFF87171);
            int borderCol = (theme.primary & 0x00FFFFFF) | 0x77000000;

            graphics.fill(x, nextY, x + boxW, nextY + boxH, 0xCC0A0F18);
            graphics.fill(x, nextY, x + 2, nextY + boxH, fpsColor);
            graphics.outline(x, nextY, boxW, boxH, borderCol);
            graphics.text(mc.font, cachedText, x + 7, nextY + 4, 0xFFF1F5F9, true);

            nextY += boxH + 2;

            if (cfg.showHudGraph && cachedSparkline != null) {
                ((GuiGraphicsExtractorAccessor) graphics).pulseopt$getGuiRenderState().addGuiElement(cachedSparkline);
                nextY += 18;
            }
        }

        if (benchActive) {
            String benchText = AdaptiveFpsGovernor.getBenchmarkBannerText();
            int bw = mc.font.width(benchText) + 12;
            graphics.fill(x, nextY, x + bw, nextY + 14, 0xDC2A1A04);
            graphics.fill(x, nextY, x + 2, nextY + 14, 0xFFF59E0B);
            graphics.outline(x, nextY, bw, 14, 0xAAF59E0B);
            graphics.text(mc.font, benchText, x + 6, nextY + 3, 0xFFFDE68A, true);
        }
    }

    private static void refreshCachedHud(Minecraft mc, PulseOptConfig cfg) {
        cachedFps = mc.getFps();
        cachedTheme = PulseOptTheme.byId(cfg.uiTheme);
        if (cfg.showHudGraph) {
            cachedSamples = AdaptiveFpsGovernor.copyRecentFrameMs(SPARKLINE_BUF);
        } else {
            cachedSamples = 0;
        }

        SB.setLength(0);
        SB.append("PULSEOPT  ").append(cachedFps).append(" FPS");
        if (cfg.showHudDetails) {
            SB.append("  1%:").append(AdaptiveFpsGovernor.getOnePercentLowFps());
            double ms = AdaptiveFpsGovernor.getAvgFrameMs();
            int whole = (int) ms;
            int frac = (int) Math.round((ms - whole) * 10.0);
            if (frac == 10) { whole++; frac = 0; }
            SB.append("  ").append(whole).append('.').append(frac).append("ms");
        }
        SB.append("  |  ").append(AdaptiveFpsGovernor.getStatusTag());
        if (cfg.adaptiveFpsGovernor) {
            int pct = (int) Math.round(AdaptiveFpsGovernor.getScale() * 100.0);
            if (pct < 100) {
                SB.append(' ').append(pct).append('%');
            }
        }
        int entCulled = AdaptiveFpsGovernor.getLastFrameEntitiesCulled();
        int beCulled = AdaptiveFpsGovernor.getLastFrameBlockEntitiesCulled();
        int layersCulled = AdaptiveFpsGovernor.getLastFrameLayersCulled();
        if (entCulled > 0 || beCulled > 0 || layersCulled > 0) {
            SB.append("  |");
            if (entCulled > 0) SB.append(" -").append(entCulled).append('e');
            if (layersCulled > 0) SB.append(" -").append(layersCulled).append('l');
            if (beCulled > 0) SB.append(" -").append(beCulled).append("be");
        }
        if (cfg.showHudDetails) {
            Runtime rt = Runtime.getRuntime();
            long max = rt.maxMemory();
            if (max > 0) {
                int ramPct = (int) Math.round(((rt.totalMemory() - rt.freeMemory()) * 100.0) / max);
                SB.append("  |  RAM ").append(ramPct).append('%');
            }
        }
        cachedText = SB.toString();
        cachedTextW = mc.font.width(cachedText);

        if (cfg.showHudGraph && cachedSamples > 2) {
            int x = 6;
            int gy = 23; // 6 + 15 + 2
            int boxW = cachedTextW + 14;
            int gw = Math.min(boxW, SPARKLINE_BUF.length * 2 + 4);
            int gh = 16;
            int bars = Math.min(cachedSamples, (gw - 4) / 2);
            int startIdx = cachedSamples - bars;
            double peakMs = 0.0;
            for (int i = 0; i < bars; i++) {
                double m = SPARKLINE_BUF[startIdx + i];
                if (m > peakMs) peakMs = m;
            }
            double hudCeil = peakMs <= 6.8 ? 8.0 : (peakMs <= 14.0 ? 16.0 : 25.0);
            int goodCol = (cachedTheme.secondary & 0x00FFFFFF) | 0xDD000000;
            for (int i = 0; i < bars; i++) {
                double ms = SPARKLINE_BUF[startIdx + i];
                double norm = Math.clamp(ms / hudCeil, 0.08, 1.0);
                int barH = Math.max(1, (int) Math.round(norm * (gh - 3)));
                BAR_TOPS[i] = gy + gh - 2 - barH;
                BAR_COLORS[i] = ms <= 8.5 ? goodCol : (ms <= 16.7 ? 0xDDFBBF24 : 0xDDF87171);
            }
            cachedSparkline = new PulseSparklineRenderState(x, gy, gw, gh, bars, BAR_TOPS, BAR_COLORS);
        } else {
            cachedSparkline = null;
        }
    }
}
