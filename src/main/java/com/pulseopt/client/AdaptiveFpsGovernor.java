package com.pulseopt.client;

import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Arrays;

/**
 * PulseOpt 8.0 SINGULARITY Core Performance Engine:
 * - Warm-started smoothedFps (no premature Turbo drop on 300+ FPS PCs!).
 * - Zero-alloc LightCache frame timestamp sync.
 * - Automated A/B Live Comparison Benchmark (/pulseopt compare -> 5s OFF vs 5s ON).
 * - Live Real-Time Bottleneck Analyzer for the Dashboard.
 */
public final class AdaptiveFpsGovernor {
    public static final int RING_SIZE = 120;
    private static final long[] FRAME_TIMES_NS = new long[RING_SIZE];
    private static final long[] SORT_BUFFER_NS = new long[RING_SIZE];
    private static int ringIndex = 0;
    private static int ringCount = 0;
    private static long lastFrameNanos = 0L;

    private static volatile double scale = 1.0;
    private static volatile Thread renderThread = null;
    private static volatile int smoothedFps = 0; // 0 = not warmed up yet!
    private static volatile int onePercentLowFps = 60;
    private static volatile int pointOnePercentLowFps = 60;
    private static volatile int stabilityScore = 100; // 0..100% Frame-time consistency metric (v10.0 ZENITH!)
    private static final long BASE_EPOCH_MS = System.currentTimeMillis();
    private static final long BASE_NANO = System.nanoTime();
    private static volatile long cachedFrameTimeMs = BASE_EPOCH_MS;
    private static volatile double avgFrameMs = 16.6;
    private static volatile long savedOpsPerSec = 0L;
    private static long lastSavedSnapshot = 0L;
    private static long lastSampleNanos = 0L;

    private static boolean renderPriorityBoosted = false;
    private static double savedVanillaEntityScale = -1.0;
    private static int savedVanillaRenderDistance = -1;
    private static long lastChunkAdjustNanos = 0L;
    private static int lowFpsStreakSamples = 0;
    private static int highFpsStreakSamples = 0;
    private static long lastAutoGcNanos = 0L;

    // Cached 3D Camera Basis & View-Cone Frustum Tangents
    private static volatile boolean hasCamera = false;
    private static volatile double camX, camY, camZ;
    private static volatile double lookX, lookY, lookZ;
    private static volatile double upX, upY, upZ;
    private static volatile double leftX, leftY, leftZ;
    private static volatile double tanHalfV = 1.25;
    private static volatile double tanHalfH = 2.15;
    private static float cachedFovDeg = -1.0f;
    private static int cachedWinW = -1;
    private static int cachedWinH = -1;

    // Per-frame render counters
    private static int entitiesRenderedThisFrame = 0;
    private static int entitiesCulledThisFrame = 0;
    private static int blockEntitiesRenderedThisFrame = 0;
    private static int blockEntitiesCulledThisFrame = 0;
    private static int layersCulledThisFrame = 0;

    private static volatile int lastFrameEntitiesCulled = 0;
    private static volatile int lastFrameBlockEntitiesCulled = 0;
    private static volatile int lastFrameLayersCulled = 0;

    // Built-in FPS Benchmark + Automated A/B Compare Mode
    public record BenchResult(String preset, int avgFps, int onePercentLow, int pointOneLow, double avgMs, long savedOps) {}
    private static volatile BenchResult prevBench = null;
    private static volatile BenchResult lastBench = null;

    private static boolean benchRunning = false;
    private static int comparePhase = 0; // 0=normal, 1=A/B OFF phase, 2=A/B ON phase
    private static boolean savedEnabledBeforeCompare = true;
    private static BenchResult compareOffResult = null;

    private static long benchStartNanos = 0L;
    private static long benchWarmupUntilNanos = 0L;
    private static long benchEndNanos = 0L;
    private static int benchFrameCount = 0;
    private static long benchTotalNanos = 0L;
    private static long benchMinFrameNs = Long.MAX_VALUE;
    private static long benchMaxFrameNs = 0L;
    private static long benchStartSavedOps = 0L;
    private static final long[] benchSamples = new long[32768];
    private static int benchSampleCount = 0;

    private AdaptiveFpsGovernor() {
    }

    public static void onMenuFrameTick() {
        if (renderThread == null) {
            renderThread = Thread.currentThread();
            com.pulseopt.util.BiomeLookupCache.setRenderThread(renderThread);
        }
        long now = System.nanoTime();
        long nowMs = BASE_EPOCH_MS + ((now - BASE_NANO) / 1_000_000L);
        cachedFrameTimeMs = nowMs;
        FrameThresholds.frameSeq++;
        LightCache.onFrameTick(nowMs);
        FrameThresholds.updateIfNeeded(PulseOptConfig.get(), scale, false);
    }

    public static void onFrameStart() {
        if (renderThread == null) {
            renderThread = Thread.currentThread();
            com.pulseopt.util.BiomeLookupCache.setRenderThread(renderThread);
        }
        long now = System.nanoTime();
        long nowMs = BASE_EPOCH_MS + ((now - BASE_NANO) / 1_000_000L);
        cachedFrameTimeMs = nowMs;
        FrameThresholds.frameSeq++;
        LightCache.onFrameTick(nowMs);
        FrameThresholds.updateIfNeeded(PulseOptConfig.get(), scale, false);

        boolean needFrameMetrics = benchRunning || FrameThresholds.showFpsHud || PulseOptStats.UI_OPEN;
        if (needFrameMetrics) {
            if (lastFrameNanos != 0L) {
                long dt = now - lastFrameNanos;
                if (dt > 100_000L && dt <= 250_000_000L) {
                    FRAME_TIMES_NS[ringIndex] = dt;
                    ringIndex = (ringIndex + 1) % RING_SIZE;
                    if (ringCount < RING_SIZE) {
                        ringCount++;
                    }
                    if (dt > 33_333_333L) {
                        PulseOptStats.STUTTER_SPIKES.inc();
                    }
                    if (benchRunning) {
                        recordBenchFrame(now, dt);
                    }
                } else if (benchRunning && now >= benchEndNanos) {
                    finishBenchmarkPhase();
                }
            }
            lastFrameNanos = now;
        } else {
            lastFrameNanos = 0L;
        }

        lastFrameEntitiesCulled = entitiesCulledThisFrame;
        lastFrameBlockEntitiesCulled = blockEntitiesCulledThisFrame;
        lastFrameLayersCulled = layersCulledThisFrame;
        entitiesRenderedThisFrame = 0;
        entitiesCulledThisFrame = 0;
        blockEntitiesRenderedThisFrame = 0;
        blockEntitiesCulledThisFrame = 0;
        layersCulledThisFrame = 0;

        Minecraft mc = Minecraft.getInstance();
        if (FrameThresholds.enabled && mc.gameRenderer != null && mc.gameRenderer.mainCamera() != null) {
            Camera cam = mc.gameRenderer.mainCamera();
            Vec3 pos = cam.position();
            Vector3fc fwd = cam.forwardVector();
            Vector3fc up = cam.upVector();
            Vector3fc left = cam.leftVector();

            camX = pos.x;
            camY = pos.y;
            camZ = pos.z;
            lookX = fwd.x();
            lookY = fwd.y();
            lookZ = fwd.z();
            upX = up.x();
            upY = up.y();
            upZ = up.z();
            leftX = left.x();
            leftY = left.y();
            leftZ = left.z();

            float fovDeg = cam.getFov();
            if (!Float.isFinite(fovDeg) || fovDeg < 30.0f || fovDeg > 160.0f) {
                fovDeg = 90.0f;
            }
            int winW = mc.getWindow() != null ? mc.getWindow().getWidth() : 16;
            int winH = mc.getWindow() != null ? mc.getWindow().getHeight() : 9;
            if (fovDeg != cachedFovDeg || winW != cachedWinW || winH != cachedWinH) {
                cachedFovDeg = fovDeg;
                cachedWinW = winW;
                cachedWinH = winH;
                double paddedHalfRad = Math.toRadians(Math.min(84.0, fovDeg * 0.5 + 18.0));
                tanHalfV = Math.tan(paddedHalfRad);
                double aspect = (winH > 0) ? ((double) winW / (double) winH) : 1.7778;
                if (!Double.isFinite(aspect) || aspect < 0.5 || aspect > 4.5) aspect = 1.7778;
                tanHalfH = tanHalfV * aspect;
            }
            hasCamera = true;
        } else {
            hasCamera = false;
        }

        if (now - lastSampleNanos < 250_000_000L) {
            return;
        }
        long elapsedSampleNs = now - lastSampleNanos;
        lastSampleNanos = now;

        PulseOptConfig cfg = PulseOptConfig.get();
        FrameThresholds.updateIfNeeded(cfg, scale, true);
        applyRenderThreadPriority(cfg.enabled && cfg.boostRenderThreadPriority);

        boolean uiOrHudVisible = FrameThresholds.showFpsHud || PulseOptStats.UI_OPEN;
        if (uiOrHudVisible) {
            if (PulseOptStats.TRACKING) {
                long totalNow = PulseOptStats.totalSaved();
                if (elapsedSampleNs > 0L && lastSavedSnapshot > 0L && totalNow >= lastSavedSnapshot) {
                    long instantRate = Math.round(((totalNow - lastSavedSnapshot) * 1_000_000_000.0) / elapsedSampleNs);
                    savedOpsPerSec = Math.round(savedOpsPerSec * 0.5 + instantRate * 0.5);
                }
                lastSavedSnapshot = totalNow;
            }
            updateFrameMetrics();
        }

        if (!cfg.enabled || !cfg.adaptiveFpsGovernor) {
            scale = 1.0;
            restoreVanillaSettings(mc);
            return;
        }

        int currentFps = mc.getFps();
        if (currentFps <= 0) {
            return;
        }

        // BUGFIX #4: Warm-start smoothedFps directly on first valid reading!
        if (smoothedFps <= 0) {
            smoothedFps = currentFps;
        } else {
            smoothedFps = (int) Math.round(smoothedFps * 0.65 + currentFps * 0.35);
        }
        int target = Math.max(30, cfg.targetFps);

        // BUGFIX v9.1: Smart FPS-aware scale floor!
        // Never panic-collapse distances to 40% when the game is already running smoothly at 140-400 FPS!
        double minScale;
        if (smoothedFps >= 140) {
            minScale = 0.85;
        } else if (smoothedFps >= 75) {
            minScale = 0.72;
        } else if (smoothedFps >= 45) {
            minScale = 0.58;
        } else {
            minScale = 0.45;
        }

        if (smoothedFps < target * 0.85) {
            double deficit = (double) (target - smoothedFps) / target;
            double step = Math.clamp(deficit * 0.10, 0.02, 0.07);
            scale = Math.max(minScale, scale - step);
        } else if (smoothedFps >= target * 0.96 || scale < minScale) {
            scale = Math.min(1.0, scale + 0.04);
        }

        if (cfg.dynamicVanillaEntityScale && mc.options != null) {
            if (savedVanillaEntityScale < 0.0) {
                savedVanillaEntityScale = mc.options.entityDistanceScaling().get();
            }
            double desired = Math.clamp(savedVanillaEntityScale * scale, 0.5, savedVanillaEntityScale);
            double current = mc.options.entityDistanceScaling().get();
            if (Math.abs(current - desired) >= 0.05) {
                mc.options.entityDistanceScaling().set(Math.round(desired * 20.0) / 20.0);
            }
        } else {
            restoreVanillaEntityScale(mc);
        }

        if (cfg.dynamicChunkDistance && mc.options != null && mc.level != null) {
            if (savedVanillaRenderDistance < 0) {
                savedVanillaRenderDistance = mc.options.renderDistance().get();
            }
            if (smoothedFps < target * 0.65) {
                lowFpsStreakSamples++;
                highFpsStreakSamples = 0;
            } else if (smoothedFps >= target * 1.05) {
                highFpsStreakSamples++;
                lowFpsStreakSamples = 0;
            } else {
                lowFpsStreakSamples = Math.max(0, lowFpsStreakSamples - 1);
                highFpsStreakSamples = Math.max(0, highFpsStreakSamples - 1);
            }

            if (now - lastChunkAdjustNanos >= 8_000_000_000L) {
                int currentRd = mc.options.renderDistance().get();
                int minRd = Math.min(savedVanillaRenderDistance, cfg.minDynamicRenderDistance);
                if (lowFpsStreakSamples >= 20 && currentRd > minRd) {
                    mc.options.renderDistance().set(Math.max(minRd, currentRd - 1));
                    lastChunkAdjustNanos = now;
                    lowFpsStreakSamples = 0;
                } else if (highFpsStreakSamples >= 40 && currentRd < savedVanillaRenderDistance) {
                    mc.options.renderDistance().set(Math.min(savedVanillaRenderDistance, currentRd + 1));
                    lastChunkAdjustNanos = now;
                    highFpsStreakSamples = 0;
                }
            }
        } else {
            restoreVanillaRenderDistance(mc);
        }
    }

    /**
     * Real-time bottleneck diagnosis for the Dashboard banner.
     */
    public static String diagnoseBottleneck() {
        Runtime rt = Runtime.getRuntime();
        int ramPct = rt.maxMemory() > 0
                ? (int) Math.round(((rt.totalMemory() - rt.freeMemory()) * 100.0) / rt.maxMemory()) : 0;
        if (ramPct >= 86) {
            return "ДИАГНОСТИКА: Высокая загрузка RAM (" + ramPct + "%) — нажмите «Очистить RAM»";
        }
        if (lastFrameEntitiesCulled >= 35) {
            return "ДИАГНОСТИКА: Тяжёлая сцена сущностей (-" + lastFrameEntitiesCulled + "e/кадр снято движком)";
        }
        if (lastFrameBlockEntitiesCulled >= 30) {
            return "ДИАГНОСТИКА: Много сундуков/табличек (-" + lastFrameBlockEntitiesCulled + "be/кадр снято движком)";
        }
        if (avgFrameMs > 16.7) {
            return "ДИАГНОСТИКА: Нагрузка GPU/CPU (" + String.format("%.1f мс", avgFrameMs) + ") — попробуйте AGGRESSIVE/ULTRA";
        }
        if (onePercentLowFps > 0 && smoothedFps > 0 && onePercentLowFps < smoothedFps * 0.45) {
            return "ДИАГНОСТИКА: Скачки frame-time (1% Low " + onePercentLowFps + ") — помогает GPU TexThrottle";
        }
        return "ДИАГНОСТИКА: Идеально сбалансировано • Движок экономит " + savedOpsPerSec + " оп/сек";
    }

    private static void applyRenderThreadPriority(boolean boost) {
        if (com.pulseopt.compat.PulseOptMixinPlugin.hasStutterFix()) {
            return;
        }
        if (boost == renderPriorityBoosted) {
            return;
        }
        try {
            Thread.currentThread().setPriority(boost ? Math.min(Thread.MAX_PRIORITY, Thread.NORM_PRIORITY + 2) : Thread.NORM_PRIORITY);
            renderPriorityBoosted = boost;
        } catch (SecurityException ignored) {
        }
    }

    public static boolean isOutsideViewCone(double dx, double dy, double dz, double marginBlocks) {
        if (!hasCamera) {
            return false;
        }
        double z = dx * lookX + dy * lookY + dz * lookZ;
        if (z < -marginBlocks) {
            return true;
        }
        if (z <= 0.0) {
            return false;
        }
        double x = Math.abs(dx * leftX + dy * leftY + dz * leftZ);
        if (x > z * tanHalfH + marginBlocks) {
            return true;
        }
        double y = Math.abs(dx * upX + dy * upY + dz * upZ);
        return y > z * tanHalfV + marginBlocks;
    }

    public static boolean isBehindCamera(double dx, double dy, double dz, double distSq, double cosThresholdSq) {
        if (!hasCamera) {
            return false;
        }
        double dot = dx * lookX + dy * lookY + dz * lookZ;
        return dot < 0.0 && (dot * dot) > (cosThresholdSq * distSq);
    }

    public static void trySmartMenuGc() {
        PulseOptConfig cfg = PulseOptConfig.get();
        if (!cfg.enabled || !cfg.smartMenuGc) {
            return;
        }
        long now = System.nanoTime();
        if (now - lastAutoGcNanos < 60_000_000_000L) {
            return;
        }
        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        if (max <= 0) return;
        double usedPct = (rt.totalMemory() - rt.freeMemory()) * 100.0 / max;
        if (usedPct >= 82.0) {
            lastAutoGcNanos = now;
            SoundDedupeCache.clear();
            LightCache.clearAll();
            EntityShadowCache.clearAll();
            StringWidthCache.invalidateAll();
            StringVisualOrderCache.clearNow();
            PreparedTextCache.clearNow();
            WorldTextPrepareCache.clearNow();
            BlockTintFastCache.clearNow();
            GuiItemStateCache.clearNow();
            GroundItemStateCache.clearNow();
            WeatherColumnCache.clearNow();
            WallOcclusionCuller.clearNow();
            BlockEntityStateCache.clearNow();
            DistantEntityStateCache.clearNow();
            com.pulseopt.util.BiomeLookupCache.invalidateAll();
            System.gc();
        }
    }

    public static void restoreVanillaEntityScale(Minecraft mc) {
        if (savedVanillaEntityScale > 0.0 && mc != null && mc.options != null) {
            mc.options.entityDistanceScaling().set(savedVanillaEntityScale);
            savedVanillaEntityScale = -1.0;
        }
    }

    public static void restoreVanillaRenderDistance(Minecraft mc) {
        if (savedVanillaRenderDistance > 0 && mc != null && mc.options != null) {
            mc.options.renderDistance().set(savedVanillaRenderDistance);
            savedVanillaRenderDistance = -1;
            lowFpsStreakSamples = 0;
            highFpsStreakSamples = 0;
        }
    }

    public static void restoreVanillaSettings(Minecraft mc) {
        restoreVanillaEntityScale(mc);
        restoreVanillaRenderDistance(mc);
        applyRenderThreadPriority(false);
    }

    private static void updateFrameMetrics() {
        int n = ringCount;
        if (n < 5) {
            return;
        }
        long sum = 0L;
        for (int i = 0; i < n; i++) {
            long t = FRAME_TIMES_NS[i];
            SORT_BUFFER_NS[i] = t;
            sum += t;
        }
        avgFrameMs = (sum / (double) n) / 1_000_000.0;

        Arrays.sort(SORT_BUFFER_NS, 0, n);
        int worst1Pct = Math.max(1, n / 50);
        long worstSum = 0L;
        for (int i = n - worst1Pct; i < n; i++) {
            worstSum += SORT_BUFFER_NS[i];
        }
        double worstAvgNs = worstSum / (double) worst1Pct;
        onePercentLowFps = worstAvgNs > 1.0 ? (int) Math.round(1_000_000_000.0 / worstAvgNs) : Math.max(1, smoothedFps);

        long worstSingle = SORT_BUFFER_NS[n - 1];
        pointOnePercentLowFps = worstSingle > 1L ? (int) Math.round(1_000_000_000.0 / worstSingle) : onePercentLowFps;

        // v10.0 ZENITH: Frame-time stability score (100% = zero stutter, based on p95/median spread)
        long medianNs = SORT_BUFFER_NS[n / 2];
        long p95Ns = SORT_BUFFER_NS[Math.min(n - 1, (int) (n * 0.95))];
        if (medianNs > 0L) {
            double ratio = (double) p95Ns / (double) medianNs;
            // ratio 1.0 -> 100%, ratio 2.5 -> 55%, ratio >= 4.0 -> 10%
            stabilityScore = (int) Math.clamp(Math.round(100.0 - Math.max(0.0, ratio - 1.08) * 32.0), 10L, 100L);
        }
    }

    public static int copyRecentFrameMs(double[] out) {
        int count = Math.min(ringCount, out.length);
        if (count <= 0) {
            return 0;
        }
        int start = (ringIndex - count + RING_SIZE) % RING_SIZE;
        for (int i = 0; i < count; i++) {
            out[i] = FRAME_TIMES_NS[(start + i) % RING_SIZE] / 1_000_000.0;
        }
        return count;
    }

    public static boolean isRenderThread() { return Thread.currentThread() == renderThread; }
    public static boolean hasCamera() { return hasCamera; }
    public static double getCamX() { return camX; }
    public static double getCamY() { return camY; }
    public static double getCamZ() { return camZ; }
    public static double getScale() { return scale; }
    public static int getOnePercentLowFps() { return onePercentLowFps; }
    public static int getPointOnePercentLowFps() { return pointOnePercentLowFps; }
    public static int getStabilityScore() { return stabilityScore; }
    public static long getFrameTimeMs() { return cachedFrameTimeMs; }
    public static double getAvgFrameMs() { return avgFrameMs; }
    public static long getSavedOpsPerSec() { return savedOpsPerSec; }
    public static int getLastFrameEntitiesCulled() { return lastFrameEntitiesCulled; }
    public static int getLastFrameBlockEntitiesCulled() { return lastFrameBlockEntitiesCulled; }
    public static int getLastFrameLayersCulled() { return lastFrameLayersCulled; }
    public static BenchResult getLastBench() { return lastBench; }
    public static BenchResult getPrevBench() { return prevBench; }

    public static String getStatusTag() {
        if (!PulseOptConfig.get().adaptiveFpsGovernor) {
            return PulseOptConfig.get().presetName;
        }
        double s = scale;
        if (s >= 0.95) return "ALPHA";
        if (s >= 0.78) return "BOOST";
        if (s >= 0.58) return "TURBO";
        return "HYPER";
    }

    public static int incrementEntitiesRendered() { return ++entitiesRenderedThisFrame; }
    public static void recordEntityCulled() { entitiesCulledThisFrame++; }
    public static int incrementBlockEntitiesRendered() { return ++blockEntitiesRenderedThisFrame; }
    public static void recordBlockEntityCulled() { blockEntitiesCulledThisFrame++; }
    public static void recordLayerCulled() { layersCulledThisFrame++; }

    // === Benchmarks: Standard & Automated A/B Live Compare ===

    public static void startBenchmark(int seconds) {
        comparePhase = 0;
        beginBenchWindow(Math.clamp(seconds, 3, 60));
    }

    public static boolean isCompareRunning() { return comparePhase != 0; }
    public static boolean getSavedEnabledBeforeCompare() { return savedEnabledBeforeCompare; }

    public static void startCompareBenchmark() {
        PulseOptConfig cfg = PulseOptConfig.get();
        // BUGFIX v9.0: Never overwrite savedEnabledBeforeCompare if an A/B compare is already running!
        if (comparePhase == 0) {
            savedEnabledBeforeCompare = cfg.enabled;
        }
        PulseOptConfig.COMPARE_SAVED_ENABLED = savedEnabledBeforeCompare;
        PulseOptConfig.COMPARE_BENCH_ACTIVE = true;
        comparePhase = 1; // Phase 1: 5s PulseOpt OFF
        compareOffResult = null;
        cfg.enabled = false;
        cfg.sanitize();
        FrameThresholds.update(cfg, scale);
        LightCache.clearAll();
        EntityShadowCache.clearAll();
        StringWidthCache.invalidateAll();
        StringVisualOrderCache.clearNow();
        PreparedTextCache.clearNow();
        WorldTextPrepareCache.clearNow();
        BlockTintFastCache.clearNow();
        GuiItemStateCache.clearNow();
        GroundItemStateCache.clearNow();
        WeatherColumnCache.clearNow();
        WallOcclusionCuller.clearNow();
        BlockEntityStateCache.clearNow();
        DistantEntityStateCache.clearNow();
        beginBenchWindow(5, true);
    }

    private static void beginBenchWindow(int seconds) {
        beginBenchWindow(seconds, false);
    }

    private static void beginBenchWindow(int seconds, boolean withWarmup) {
        long now = System.nanoTime();
        long warmupNs = withWarmup ? 250_000_000L : 0L;
        benchRunning = true;
        benchWarmupUntilNanos = now + warmupNs;
        benchStartNanos = benchWarmupUntilNanos;
        benchEndNanos = benchStartNanos + seconds * 1_000_000_000L;
        benchFrameCount = 0;
        benchTotalNanos = 0L;
        benchMinFrameNs = Long.MAX_VALUE;
        benchMaxFrameNs = 0L;
        benchSampleCount = 0;
        benchStartSavedOps = PulseOptStats.totalSaved();
    }

    public static boolean isBenchmarkRunning() { return benchRunning; }

    public static String getBenchmarkBannerText() {
        int rem = getBenchmarkRemainingSec();
        if (comparePhase == 1) {
            return "A/B ТЕСТ [1/2 БЕЗ PULSEOPT]: " + rem + "с (не двигайтесь)...";
        }
        if (comparePhase == 2) {
            return "A/B ТЕСТ [2/2 С PULSEOPT]: " + rem + "с...";
        }
        return "PULSEOPT BENCHMARK: осталось " + rem + "с...";
    }

    public static int getBenchmarkRemainingSec() {
        if (!benchRunning) return 0;
        long remNs = benchEndNanos - System.nanoTime();
        return Math.max(0, (int) Math.ceil(remNs / 1_000_000_000.0));
    }

    private static void recordBenchFrame(long now, long dt) {
        if (!benchRunning) return;
        if (now < benchWarmupUntilNanos) {
            benchStartSavedOps = PulseOptStats.totalSaved();
            return;
        }
        benchFrameCount++;
        benchTotalNanos += dt;
        if (dt < benchMinFrameNs) benchMinFrameNs = dt;
        if (dt > benchMaxFrameNs) benchMaxFrameNs = dt;
        if (benchSampleCount < benchSamples.length) {
            benchSamples[benchSampleCount++] = dt;
        }
        if (now >= benchEndNanos) {
            finishBenchmarkPhase();
        }
    }

    private static void finishBenchmarkPhase() {
        benchRunning = false;
        Minecraft mc = Minecraft.getInstance();
        PulseOptConfig cfg = PulseOptConfig.get();

        double elapsedSec = (benchEndNanos - benchStartNanos) / 1_000_000_000.0;
        double avgMs = benchFrameCount > 0 ? (benchTotalNanos / (double) benchFrameCount) / 1_000_000.0 : 16.6;
        int avgFps = (int) Math.round(benchFrameCount / Math.max(0.1, elapsedSec));
        int maxFps = benchMinFrameNs > 0 && benchMinFrameNs < Long.MAX_VALUE ? (int) Math.round(1_000_000_000.0 / benchMinFrameNs) : avgFps;
        int minFps = benchMaxFrameNs > 0 ? (int) Math.round(1_000_000_000.0 / benchMaxFrameNs) : avgFps;

        int onePctLow = minFps;
        int pointOneLow = minFps;
        if (benchSampleCount > 10) {
            Arrays.sort(benchSamples, 0, benchSampleCount);
            int worst1 = Math.max(1, benchSampleCount / 100);
            long sum1 = 0L;
            for (int i = benchSampleCount - worst1; i < benchSampleCount; i++) sum1 += benchSamples[i];
            onePctLow = (int) Math.round(1_000_000_000.0 / (sum1 / (double) worst1));

            int worst01 = Math.max(1, benchSampleCount / 1000);
            long sum01 = 0L;
            for (int i = benchSampleCount - worst01; i < benchSampleCount; i++) sum01 += benchSamples[i];
            pointOneLow = (int) Math.round(1_000_000_000.0 / (sum01 / (double) worst01));
        }

        long savedDelta = Math.max(0L, PulseOptStats.totalSaved() - benchStartSavedOps);

        // Automated A/B Compare state machine
        if (comparePhase == 1) {
            compareOffResult = new BenchResult("OFF", avgFps, onePctLow, pointOneLow, avgMs, 0);
            comparePhase = 2;
            cfg.enabled = true;
            cfg.sanitize();
            FrameThresholds.update(cfg, scale);
            LightCache.clearAll();
            EntityShadowCache.clearAll();
            StringWidthCache.invalidateAll();
            StringVisualOrderCache.clearNow();
            PreparedTextCache.clearNow();
            WorldTextPrepareCache.clearNow();
            BlockTintFastCache.clearNow();
            GuiItemStateCache.clearNow();
            GroundItemStateCache.clearNow();
            WeatherColumnCache.clearNow();
            WallOcclusionCuller.clearNow();
            BlockEntityStateCache.clearNow();
            DistantEntityStateCache.clearNow();
            if (mc.player != null) {
                mc.player.sendSystemMessage(Component.literal("[PulseOpt A/B] Фаза 1 (ВЫКЛ): " + avgFps
                                + " FPS (1% Low: " + onePctLow + "). Замер фазы 2 (ВКЛ)...")
                        .withStyle(ChatFormatting.YELLOW));
            }
            beginBenchWindow(5, true);
            return;
        }

        if (comparePhase == 2) {
            comparePhase = 0;
            PulseOptConfig.COMPARE_BENCH_ACTIVE = false;
            cfg.enabled = savedEnabledBeforeCompare;
            cfg.sanitize();
            FrameThresholds.update(cfg, scale);
            BenchResult onRes = new BenchResult(cfg.presetName, avgFps, onePctLow, pointOneLow, avgMs, savedDelta);
            prevBench = compareOffResult;
            lastBench = onRes;
            if (mc.player != null && compareOffResult != null) {
                int dFps = onRes.avgFps - compareOffResult.avgFps;
                int dLow = onRes.onePercentLow - compareOffResult.onePercentLow;
                double pct = compareOffResult.avgFps > 0 ? (dFps * 100.0 / compareOffResult.avgFps) : 0.0;
                String sF = dFps >= 0 ? "+" : "";
                String sL = dLow >= 0 ? "+" : "";
                String opsText = PulseOptStats.TRACKING ? (" | Сэкономлено: " + savedDelta + " оп.") : " | Телеметрия: OFF (0% оверхед)";
                mc.player.sendSystemMessage(Component.literal("=== PulseOpt 0.1.0-alpha A/B СРАВНЕНИЕ (OFF vs " + cfg.presetName + ") ===")
                        .withStyle(ChatFormatting.GOLD));
                mc.player.sendSystemMessage(Component.literal(String.format(
                                "ВЫКЛ: %d FPS (1%%: %d)  ->  ВКЛ: %d FPS (1%%: %d)",
                                compareOffResult.avgFps, compareOffResult.onePercentLow, onRes.avgFps, onRes.onePercentLow))
                        .withStyle(ChatFormatting.WHITE));
                mc.player.sendSystemMessage(Component.literal(String.format(
                                "РЕАЛЬНЫЙ ПРИРОСТ: %s%d FPS (%s%.1f%%) | 1%% Low: %s%d FPS%s",
                                sF, dFps, sF, pct, sL, dLow, opsText))
                        .withStyle(dFps >= 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
                if (!cfg.enabled) {
                    mc.player.sendSystemMessage(Component.literal(
                                    "[PulseOpt] Примечание: движок был выключен до теста — включите его в [F9] или /pulseopt toggle all.")
                            .withStyle(ChatFormatting.YELLOW));
                }
            }
            return;
        }

        if (mc.player == null || benchFrameCount < 2) {
            return;
        }

        prevBench = lastBench;
        lastBench = new BenchResult(cfg.presetName, avgFps, onePctLow, pointOneLow, avgMs, savedDelta);

        mc.player.sendSystemMessage(Component.literal("=== PulseOpt 0.1.0-alpha Benchmark (" + cfg.presetName + ") ===")
                .withStyle(ChatFormatting.GOLD));
        mc.player.sendSystemMessage(Component.literal(String.format(
                        "Avg: %d FPS | 1%% Low: %d | 0.1%% Low: %d | Min/Max: %d/%d | %.2f мс",
                        avgFps, onePctLow, pointOneLow, minFps, maxFps, avgMs))
                .withStyle(ChatFormatting.GREEN));
        if (prevBench != null) {
            int dFps = lastBench.avgFps - prevBench.avgFps;
            int dLow = lastBench.onePercentLow - prevBench.onePercentLow;
            double pct = prevBench.avgFps > 0 ? (dFps * 100.0 / prevBench.avgFps) : 0.0;
            String signFps = dFps >= 0 ? "+" : "";
            String signLow = dLow >= 0 ? "+" : "";
            mc.player.sendSystemMessage(Component.literal(String.format(
                            "Сравнение с (%s): %s%d FPS (%s%.1f%%) | 1%% Low: %s%d FPS",
                            prevBench.preset, signFps, dFps, signFps, pct, signLow, dLow))
                    .withStyle(dFps >= 0 ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
        }
        mc.player.sendSystemMessage(Component.literal("Сэкономлено операций движка: " + savedDelta
                        + " (кадров: " + benchFrameCount + ")")
                .withStyle(ChatFormatting.GRAY));
    }

    public static void reset() {
        // BUGFIX v9.0: Restore cfg.enabled if disconnected mid-A/B Compare!
        if (comparePhase != 0) {
            PulseOptConfig cfg = PulseOptConfig.get();
            PulseOptConfig.COMPARE_BENCH_ACTIVE = false;
            cfg.enabled = savedEnabledBeforeCompare;
            cfg.sanitize();
            FrameThresholds.update(cfg, scale);
            comparePhase = 0;
        }
        PulseOptHud.reset();
        restoreVanillaSettings(Minecraft.getInstance());
        LightCache.clearAll();
        EntityShadowCache.clearAll();
        StringWidthCache.invalidateAll();
        StringVisualOrderCache.clearNow();
        PreparedTextCache.clearNow();
        WorldTextPrepareCache.clearNow();
        BlockTintFastCache.clearNow();
        GuiItemStateCache.clearNow();
        GroundItemStateCache.clearNow();
        WeatherColumnCache.clearNow();
        WallOcclusionCuller.clearNow();
        BlockEntityStateCache.clearNow();
        DistantEntityStateCache.clearNow();
        com.pulseopt.util.BiomeLookupCache.invalidateAll();
        scale = 1.0;
        smoothedFps = 0;
        lastSampleNanos = 0L;
        lastFrameNanos = 0L;
        lastSavedSnapshot = 0L;
        savedOpsPerSec = 0L;
        ringIndex = 0;
        ringCount = 0;
        hasCamera = false;
        benchRunning = false;
        benchWarmupUntilNanos = 0L;
        entitiesRenderedThisFrame = 0;
        entitiesCulledThisFrame = 0;
        blockEntitiesRenderedThisFrame = 0;
        blockEntitiesCulledThisFrame = 0;
        layersCulledThisFrame = 0;
        lastFrameEntitiesCulled = 0;
        lastFrameBlockEntitiesCulled = 0;
        lastFrameLayersCulled = 0;
    }
}
