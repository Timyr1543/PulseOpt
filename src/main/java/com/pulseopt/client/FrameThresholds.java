package com.pulseopt.client;

import com.pulseopt.compat.IrisCompat;
import com.pulseopt.compat.PulseOptMixinPlugin;
import com.pulseopt.config.PulseOptConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/**
 * PulseOpt 0.3.0-alpha Render-Thread Pre-Computed Frame Snapshot (ZERO volatile reads, ZERO Math.max, ZERO dmul per entity/layer/BE!):
 * Updated ONCE per frame in AdaptiveFpsGovernor.onFrameStart() (< 50ns total!).
 * Cuts per-entity / per-layer / per-block-entity check overhead across 30+ hot render mixins from ~25 CPU ops to 2 CPU ops!
 */
public final class FrameThresholds {
    public static boolean enabled = true;
    /**
     * Monotonic render-frame counter incremented once per frame in AdaptiveFpsGovernor.onFrameStart/onMenuFrameTick.
     * Enables 1-instruction same-frame cache validation in GlyphRenderState, RenderSetup, TextureTransform, and GuiGraphics!
     */
    public static int frameSeq = 1;

    // Master engine & cache flags
    public static boolean showFpsHud = false;
    public static boolean fastGlPipeline = true;
    public static boolean irisShadersActive = false;
    public static boolean fastChunkLookupCache = true;
    public static boolean skipEmptyEntityOutlinePass = true;
    public static boolean fastFeaturePipeline = true;
    public static boolean fastGuiPipeline = true;
    public static boolean fastModelPartTransform = true;
    public static boolean fastParticleBillboards = true;
    public static boolean particleLightCache = true;
    public static boolean skipDistantParticlePhysics = true;
    public static boolean scoreboardLayoutCache = true;
    public static boolean lightmapDeltaCache = true;
    public static boolean fogUboDeltaCache = true;
    public static boolean skipIdleToastMusicTicks = true;
    public static boolean smoothLightUpdateBudget = true;
    public static boolean stationaryPickCache = true;
    public static boolean temporalEntityCache = true;
    public static boolean temporalBlockEntityCache = true;
    public static boolean blockOutlineCache = true;
    public static boolean entityShadowsEnabled = true;
    public static boolean highContrastBlockOutline = false;
    public static boolean entityLightCache = true;
    public static boolean blockEntityLightCache = true;
    public static boolean entityShadowCache = true;
    public static boolean preparedTextCache = true;
    public static boolean guiItemStateCache = true;
    public static boolean fastChestExtract = true;
    public static boolean cameraFluidCache = true;
    public static boolean weatherColumnCache = true;
    public static boolean fastDistantEquipmentExtract = true;
    public static boolean fastLayerLoopShortCircuit = true;
    public static boolean stringWidthCache = true;
    public static boolean soundDevicePollThrottle = true;
    public static boolean biomeLookupCache = true;
    public static boolean simplifyDroppedItems = true;
    public static boolean textureAtlasUploadThrottle = true;
    public static int textureAtlasUploadInterval = 2;
    public static boolean skipClouds = false;
    public static boolean fastSky = false;
    public static boolean fastWeather = false;
    public static boolean cullWorldBorder = false;
    public static boolean skipVignette = false;
    public static boolean skipClientRemoteBlockEffects = true;
    public static boolean skipClientRemoteFluids = true;
    public static boolean skipClientRemoteWallCheck = true;
    public static boolean skipClientRemotePush = true;
    public static boolean cullOffScreenPotionEffects = true;
    public static boolean cullOffScreenSprintParticles = true;
    public static boolean offScreenWaterSplashCull = true;
    public static boolean cullOffScreenWalkAnim = true;
    public static boolean throttleClientBlockEntityTicks = true;

    // Entity & occlusion culling flags
    public static boolean entityRenderCulling = true;
    public static boolean viewConeFrustumPreCull = true;
    public static boolean behindCameraCulling = true;
    public static boolean cullEmptyInvisibleArmorStands = true;
    public static boolean wallOcclusionActive = false;
    public static boolean blockEntityRenderCulling = true;
    public static boolean behindCameraBlockEntityCulling = true;

    // Layer & micro-LOD flags
    public static boolean distantLayerCulling = true;
    public static boolean cullExtraLayers = true;
    public static boolean cullDistantArmorGlintTrim = true;
    public static boolean cullDistantPlayerSecondLayer = true;
    public static boolean cullDistantItemFrameItems = true;
    public static boolean cullDistantTextDisplays = true;
    public static boolean cullSpawnerMobs = true;
    public static boolean cullDistantBannerPatterns = true;
    public static boolean cullDistantCampfireItems = true;
    public static boolean cullDistantLecternBooks = true;
    public static boolean cullDistantBellConduits = true;
    public static boolean cullDistantShelfVaultItems = true;
    public static boolean cullDistantBeacons = true;
    public static boolean cullEnchantBooks = true;
    public static boolean signTextCulling = true;
    public static boolean cullDistantFire = true;
    public static boolean shadowCulling = true;
    public static boolean cullMinorShadows = true;
    public static boolean nametagCulling = true;
    public static boolean disableEnchantmentGlint = false;

    // Client tick & particle flags
    public static boolean clientEntityTickThrottling = true;
    public static boolean behindCameraTickBoost = true;
    public static boolean staticDecorationTickSkip = true;
    public static boolean stationaryItemTickSkip = true;
    public static boolean offScreenBlockBreakCull = true;
    public static boolean animateTickThrottling = true;
    public static boolean fastAmbientBlockScan = true;
    public static boolean particleBudget = true;
    public static boolean cullAmbientParticles = false;
    public static int clientEntityTickInterval = 2;
    public static int animateTickInterval = 2;
    public static int effectiveMaxParticlesPerTick = 140;
    public static double clientEntityTickDistSq = 1024.0;
    public static double particleMaxDistSq = 2304.0;

    // Raw zero-check thresholds (<= 0 means disable all)
    public static boolean shadowCullAll = false;
    public static boolean fireCullAll = false;
    public static boolean spawnerCullAll = false;
    public static boolean enchantBookCullAll = false;
    public static boolean armorGlintCullAll = false;

    // Pre-computed SQUARED scaled distance thresholds (1 comparison per check!)
    public static double itemDistSq = 1024.0;
    public static double xpOrbDistSq = 576.0;
    public static double itemFrameDistSq = 1296.0;
    public static double itemFrameItemDistSq = 576.0;
    public static double displayDistSq = 1936.0;
    public static double textDisplayDistSq = 1024.0;
    public static double mobDistSq = 3136.0;

    public static double armorGlintDistSq = 256.0;
    public static double playerSecondLayerDistSq = 576.0;
    public static double armorLayerDistSq = 1296.0;
    public static double capeLayerDistSq = 784.0;
    public static double heldItemLayerDistSq = 1024.0;
    public static double maxLayerDistSq = 1296.0;

    public static double blockEntityDistSq = 1936.0;
    public static double spawnerMobDistSq = 144.0;
    public static double bannerPatternDistSq = 324.0;
    public static double campfireItemDistSq = 256.0;
    public static double lecternBookDistSq = 324.0;
    public static double bellDistSq = 400.0;
    public static double conduitDistSq = 784.0;
    public static double beaconBeamDistSq = 4096.0;
    public static double enchantBookDistSq = 324.0;
    public static double signTextDistSq = 400.0;

    public static double fireDistSq = 484.0;
    public static double shadowDistSq = 576.0;
    public static double nametagDistSq = 900.0;
    public static double temporalEntityDistSq = 324.0;

    // Pre-computed scaled frame caps
    public static int maxEntitiesPerFrame = 240;
    public static int maxBlockEntitiesPerFrame = 180;

    // Dirty-tracking state (avoids recomputing 125 fields + 40 Math.max/sq 350x/sec!)
    private static int lastConfigRevision = -1;
    private static boolean lastEnabled = false;
    private static double lastScale = -1.0;

    private FrameThresholds() {
    }

    public static void updateIfNeeded(PulseOptConfig cfg, double scale, boolean refreshDynamicOptions) {
        int rev = PulseOptConfig.CONFIG_REVISION;
        boolean on = cfg.enabled;
        if (rev == lastConfigRevision && on == lastEnabled && scale == lastScale) {
            if (refreshDynamicOptions && on) {
                refreshDynamic(cfg);
            }
            return;
        }
        update(cfg, scale);
    }

    private static void refreshDynamic(PulseOptConfig cfg) {
        irisShadersActive = IrisCompat.isShaderPackInUse();
        Minecraft mc = Minecraft.getInstance();
        Options opts = (mc != null) ? mc.options : null;
        if (opts != null) {
            entityShadowsEnabled = opts.entityShadows().get();
            highContrastBlockOutline = opts.highContrastBlockOutline().get();
        }
        wallOcclusionActive = cfg.wallOcclusionCulling && !PulseOptMixinPlugin.hasEntityCulling();
    }

    public static void update(PulseOptConfig cfg, double scale) {
        lastConfigRevision = PulseOptConfig.CONFIG_REVISION;
        boolean on = cfg.enabled;
        lastEnabled = on;
        lastScale = scale;
        enabled = on;
        showFpsHud = on && cfg.showFpsHud;
        if (!on) {
            wallOcclusionActive = false;
            return;
        }

        fastGlPipeline = cfg.fastGlPipeline;
        fastChunkLookupCache = cfg.fastChunkLookupCache;
        skipEmptyEntityOutlinePass = cfg.skipEmptyEntityOutlinePass;
        fastFeaturePipeline = cfg.fastFeaturePipeline;
        fastGuiPipeline = cfg.fastGuiPipeline;
        fastModelPartTransform = cfg.fastModelPartTransform;
        fastParticleBillboards = cfg.fastParticleBillboards;
        particleLightCache = cfg.particleLightCache;
        skipDistantParticlePhysics = cfg.skipDistantParticlePhysics;
        scoreboardLayoutCache = cfg.scoreboardLayoutCache;
        lightmapDeltaCache = cfg.lightmapDeltaCache;
        fogUboDeltaCache = cfg.fogUboDeltaCache;
        skipIdleToastMusicTicks = cfg.skipIdleToastMusicTicks;
        smoothLightUpdateBudget = cfg.smoothLightUpdateBudget;
        stationaryPickCache = cfg.stationaryPickCache;
        temporalEntityCache = cfg.temporalEntityCache;
        temporalBlockEntityCache = cfg.temporalBlockEntityCache;
        blockOutlineCache = cfg.blockOutlineCache;
        refreshDynamic(cfg);
        entityLightCache = cfg.entityLightCache;
        blockEntityLightCache = cfg.blockEntityLightCache;
        entityShadowCache = cfg.entityShadowCache;
        preparedTextCache = cfg.preparedTextCache;
        guiItemStateCache = cfg.guiItemStateCache;
        fastChestExtract = cfg.fastChestExtract;
        cameraFluidCache = cfg.cameraFluidCache;
        weatherColumnCache = cfg.weatherColumnCache;
        fastDistantEquipmentExtract = cfg.fastDistantEquipmentExtract;
        fastLayerLoopShortCircuit = cfg.fastLayerLoopShortCircuit;
        stringWidthCache = cfg.stringWidthCache;
        soundDevicePollThrottle = cfg.soundDevicePollThrottle;
        biomeLookupCache = cfg.biomeLookupCache;
        simplifyDroppedItems = cfg.simplifyDroppedItems;
        textureAtlasUploadThrottle = cfg.textureAtlasUploadThrottle;
        textureAtlasUploadInterval = cfg.textureAtlasUploadInterval;
        skipClouds = cfg.skipClouds;
        fastSky = cfg.fastSky;
        fastWeather = cfg.fastWeather;
        cullWorldBorder = cfg.cullWorldBorder;
        skipVignette = cfg.skipVignette;
        skipClientRemoteBlockEffects = cfg.skipClientRemoteBlockEffects;
        skipClientRemoteFluids = cfg.skipClientRemoteFluids;
        skipClientRemoteWallCheck = cfg.skipClientRemoteWallCheck;
        skipClientRemotePush = cfg.skipClientRemotePush;
        cullOffScreenPotionEffects = cfg.cullOffScreenPotionEffects;
        cullOffScreenSprintParticles = cfg.cullOffScreenSprintParticles;
        offScreenWaterSplashCull = cfg.offScreenWaterSplashCull;
        cullOffScreenWalkAnim = cfg.cullOffScreenWalkAnim;
        throttleClientBlockEntityTicks = cfg.throttleClientBlockEntityTicks;

        entityRenderCulling = cfg.entityRenderCulling;
        viewConeFrustumPreCull = cfg.viewConeFrustumPreCull;
        behindCameraCulling = cfg.behindCameraCulling;
        cullEmptyInvisibleArmorStands = cfg.cullEmptyInvisibleArmorStands;
        wallOcclusionActive = cfg.wallOcclusionCulling && !PulseOptMixinPlugin.hasEntityCulling();
        blockEntityRenderCulling = cfg.blockEntityRenderCulling;
        behindCameraBlockEntityCulling = cfg.behindCameraBlockEntityCulling;

        distantLayerCulling = cfg.distantLayerCulling;
        cullExtraLayers = cfg.cullExtraLayers;
        cullDistantArmorGlintTrim = cfg.cullDistantArmorGlintTrim;
        cullDistantPlayerSecondLayer = cfg.cullDistantPlayerSecondLayer;
        cullDistantItemFrameItems = cfg.cullDistantItemFrameItems;
        cullDistantTextDisplays = cfg.cullDistantTextDisplays;
        cullSpawnerMobs = cfg.cullSpawnerMobs;
        cullDistantBannerPatterns = cfg.cullDistantBannerPatterns;
        cullDistantCampfireItems = cfg.cullDistantCampfireItems;
        cullDistantLecternBooks = cfg.cullDistantLecternBooks;
        cullDistantBellConduits = cfg.cullDistantBellConduits;
        cullDistantShelfVaultItems = cfg.cullDistantShelfVaultItems;
        cullDistantBeacons = cfg.cullDistantBeacons;
        cullEnchantBooks = cfg.cullEnchantBooks;
        signTextCulling = cfg.signTextCulling;
        cullDistantFire = cfg.cullDistantFire;
        shadowCulling = cfg.shadowCulling;
        cullMinorShadows = cfg.cullMinorShadows;
        nametagCulling = cfg.nametagCulling;
        disableEnchantmentGlint = cfg.disableEnchantmentGlint;

        clientEntityTickThrottling = cfg.clientEntityTickThrottling;
        behindCameraTickBoost = cfg.behindCameraTickBoost;
        staticDecorationTickSkip = cfg.staticDecorationTickSkip;
        stationaryItemTickSkip = cfg.stationaryItemTickSkip;
        offScreenBlockBreakCull = cfg.offScreenBlockBreakCull;
        animateTickThrottling = cfg.animateTickThrottling;
        fastAmbientBlockScan = cfg.fastAmbientBlockScan;
        particleBudget = cfg.particleBudget;
        cullAmbientParticles = cfg.cullAmbientParticles;
        clientEntityTickInterval = cfg.clientEntityTickInterval;
        animateTickInterval = cfg.animateTickInterval;
        effectiveMaxParticlesPerTick = Math.max(5, (int) Math.round(cfg.maxParticlesPerTick * scale));
        clientEntityTickDistSq = sq(Math.max(8.0, cfg.clientEntityTickDistance * scale));
        particleMaxDistSq = sq(Math.max(12.0, cfg.particleMaxDistanceBlocks * scale));

        shadowCullAll = cfg.shadowMaxDistance <= 0.0;
        fireCullAll = cfg.fireMaxDistance <= 0.0;
        spawnerCullAll = cfg.spawnerMobMaxDistance <= 0.0;
        enchantBookCullAll = cfg.enchantBookMaxDistance <= 0.0;
        armorGlintCullAll = cfg.armorGlintMaxDistance <= 0.0;

        itemDistSq = sq(Math.max(10.0, cfg.itemRenderDistance * scale));
        xpOrbDistSq = sq(Math.max(8.0, cfg.xpOrbRenderDistance * scale));
        itemFrameDistSq = sq(Math.max(16.0, cfg.itemFrameRenderDistance * scale));
        itemFrameItemDistSq = sq(Math.max(12.0, cfg.itemFrameItemMaxDistance * scale));
        displayDistSq = sq(Math.max(18.0, cfg.displayRenderDistance * scale));
        textDisplayDistSq = sq(Math.max(12.0, cfg.textDisplayMaxDistance * scale));
        mobDistSq = sq(Math.max(16.0, cfg.mobRenderDistance * scale));

        armorGlintDistSq = armorGlintCullAll ? 0.0 : sq(Math.max(6.0, cfg.armorGlintMaxDistance * scale));
        playerSecondLayerDistSq = sq(Math.max(10.0, cfg.playerSecondLayerMaxDistance * scale));
        double armorD = Math.max(14.0, cfg.armorLayerMaxDistance * scale);
        double capeD = Math.max(12.0, cfg.capeLayerMaxDistance * scale);
        double heldD = Math.max(14.0, cfg.heldItemLayerMaxDistance * scale);
        armorLayerDistSq = sq(armorD);
        capeLayerDistSq = sq(capeD);
        heldItemLayerDistSq = sq(heldD);
        maxLayerDistSq = sq(Math.max(Math.max(16.0, armorD), Math.max(heldD, capeD)));

        blockEntityDistSq = sq(Math.max(10.0, cfg.blockEntityRenderDistance * scale));
        spawnerMobDistSq = spawnerCullAll ? 0.0 : sq(Math.max(6.0, cfg.spawnerMobMaxDistance * scale));
        bannerPatternDistSq = sq(Math.max(8.0, cfg.bannerPatternMaxDistance * scale));
        campfireItemDistSq = sq(Math.max(8.0, cfg.campfireItemMaxDistance * scale));
        lecternBookDistSq = sq(Math.max(8.0, cfg.lecternBookMaxDistance * scale));
        bellDistSq = sq(Math.max(8.0, cfg.bellMaxDistance * scale));
        conduitDistSq = sq(Math.max(10.0, cfg.conduitMaxDistance * scale));
        beaconBeamDistSq = sq(Math.max(12.0, cfg.beaconBeamMaxDistance * scale));
        enchantBookDistSq = enchantBookCullAll ? 0.0 : sq(Math.max(6.0, cfg.enchantBookMaxDistance * scale));
        signTextDistSq = sq(Math.max(6.0, cfg.signTextMaxDistance * scale));

        fireDistSq = fireCullAll ? 0.0 : sq(Math.max(6.0, cfg.fireMaxDistance * scale));
        shadowDistSq = shadowCullAll ? 0.0 : sq(Math.max(6.0, cfg.shadowMaxDistance * scale));
        nametagDistSq = sq(Math.max(14.0, cfg.nametagMaxDistance * scale));
        temporalEntityDistSq = sq(Math.max(8.0, cfg.temporalEntityDistance * scale));

        maxEntitiesPerFrame = Math.max(40, (int) Math.round(cfg.maxEntitiesPerFrame * scale));
        maxBlockEntitiesPerFrame = Math.max(20, (int) Math.round(cfg.maxBlockEntitiesPerFrame * scale));
    }

    private static double sq(double d) {
        return d * d;
    }
}
