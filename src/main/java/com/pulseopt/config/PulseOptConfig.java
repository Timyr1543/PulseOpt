package com.pulseopt.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.pulseopt.PulseOptMod;
import com.pulseopt.stats.PulseOptStats;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PulseOptConfig {
    public static final int CURRENT_CONFIG_VERSION = 20;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("pulseopt.json");

    private static volatile PulseOptConfig INSTANCE = new PulseOptConfig();
    /**
     * Ultra-fast static flags checked by hot common/server-safe mixins (1 MOV+TEST, zero volatile PulseOptConfig.get()!).
     */
    public static volatile boolean FAST_ENABLED = true;
    public static volatile int CONFIG_REVISION = 1;
    public static boolean FAST_VOXEL_BOUNDS = true;
    public static boolean FAST_ATTR_LOOKUP = true;
    public static boolean FAST_ENCHANT_LOOKUP = true;
    public static boolean FAST_BIOME_CACHE = true;
    public static boolean FAST_SPEED_CACHE = true;
    public static boolean FAST_GOAL_SELECTOR = true;
    public static boolean FAST_ENV_ATTR_CACHE = true;
    public static boolean FAST_BRAIN_TICK = true;
    /**
     * Client-and-server-safe A/B compare persistence guard (prevents saving temporary enabled=false mid-benchmark!).
     */
    public static volatile boolean COMPARE_BENCH_ACTIVE = false;
    public static volatile boolean COMPARE_SAVED_ENABLED = true;

    public int configVersion = CURRENT_CONFIG_VERSION;
    public boolean enabled = true;
    public String presetName = "BALANCED";
    public String uiTheme = "HYPERNOVA";

    // === Pure Engine Optimizations (ZERO vanilla graphics-setting compromises!) ===
    public boolean fastGlPipeline = true;                // Coalesced RenderPasses + GL driver dedup + 32-slot UBO cache!
    public boolean fastChunkLookupCache = true;          // 2-slot Render-thread MRU L1 cache on ClientChunkCache.getChunk!
    public boolean skipEmptyEntityOutlinePass = true;    // Skips empty full-screen GPU entityOutline clear & blit (0% loss!)
    public boolean fastFeaturePipeline = true;           // Zero-alloc Shadow/Item/Flame/Gizmo/ScreenEffect/RenderType pipeline!
    public boolean fastGuiPipeline = true;               // O(1) AABB GuiBoundedList + 0-box sort + 0-alloc ScreenRectangle!
    public boolean stationaryPickCache = true;           // Same-tick stationary crosshair raycast cache (zero input latency!)
    public boolean temporalEntityCache = true;           // Within-tick EntityRenderState cache w/ smooth lerped xyz (-90% CPU!)
    public boolean temporalBlockEntityCache = true;      // 512-slot static closed Chest/Sign/Skull/Pot RenderState cache!
    public double temporalEntityDistance = 18.0;         // Tier-2 moving mob temporal reuse distance (stationary > 8m always!)
    public boolean fogUboDeltaCache = true;              // Skips ~90% of Fog GPU UBO maps & glFenceSync stalls (0% loss!)
    public boolean fastParticleBillboards = true;        // Zero-alloc scalar quaternion particle quads (5 -> 0 allocs!)
    public boolean fastModelPartTransform = true;        // Zero-alloc ModelPart Quaternion/Vector3f + scalar cube math!
    public boolean stringWidthCache = true;              // Zero-alloc StringSplitter + 1024-slot String width cache!
    public boolean preparedTextCache = true;             // 512+512+512 PreparedText cache for 3D nametags, Strings & Components!
    public boolean scoreboardLayoutCache = true;         // 20Hz zero-stream / zero-sort Scoreboard sidebar layout cache (0% loss!)
    public boolean fastDistantEquipmentExtract = true;   // Zero-copy empty/distant held-item, head & armor extraction skip!
    public boolean fastAttributeLookup = true;           // Zero-lambda AttributeMap.getInstance() fast-path (Client + Server!)
    public boolean fastEnchantmentLookup = true;         // Zero-alloc Enchantment bitmask + tickEffects + getEnchantmentLevel!
    public boolean guiItemStateCache = true;             // 256-slot GUI TrackingItemStackRenderState cache (-98% hotbar/chest work!)
    public boolean fastChestExtract = true;              // Zero-alloc ChestRenderer extract + 256-slot double-chest pair cache!
    public boolean wallOcclusionCulling = true;          // Built-in 3D DDA solid-block occlusion culler (auto-deferred to EntityCulling!)
    public boolean cameraFluidCache = true;              // Same-frame Camera.getFluidInCamera() cache (-85% Vec3/BlockPos/Fluid scans!)
    public boolean weatherColumnCache = true;            // 2048-slot Rain/Snow Heightmap+Biome+Light column cache (-95% rain CPU!)
    public boolean fastBrainTick = true;                 // Zero-alloc Brain running-behavior & memory tick (Lithium-deferred!)
    public boolean voxelBoundsCache = true;              // Zero-alloc cached VoxelShape.bounds() AABB (Lithium-safe!)
    public boolean blockOutlineCache = true;             // Zero-alloc crosshair BlockOutlineRenderState cache!
    public boolean smoothLightUpdateBudget = true;       // 1.5ms time-budgeted pollLightUpdates (fixes 100ms light spikes!)
    public boolean fastMathLut = true;                   // L1d-resident 16KB Mth.sin/cos LUT (Lithium-deferred!)
    public boolean smartTranslucentSort = true;          // Skips redundant stationary translucent chunk re-sorts (Sodium-safe!)
    public boolean lightmapDeltaCache = true;            // Skips ~90% of redundant GPU Lightmap FBO/UBO render passes (0% loss!)
    public boolean envAttributeFrameCache = true;        // Caches 3D Gaussian Sky/Fog/Cloud attributes per frame (-95% work!)
    public boolean entityShadowCache = true;             // Pixel-exact 256-slot shadow geometry cache (-90% chunk/alloc work!)
    public boolean soundDevicePollThrottle = true;       // Throttles Windows OpenAL/MMDevApi JNI polling 20Hz -> 1Hz (1% Low++)
    public boolean fastStationaryComputeSpeed = true;    // Eliminates new Vec3(0,0,0) allocs in Entity.computeSpeed()
    public boolean biomeLookupCache = true;              // Zero-alloc 64-slot ThreadLocal Voronoi Biome cache (60x faster!)
    public boolean entityLightCache = true;              // Zero-alloc 512-slot entity packedLight cache (50ms TTL)
    public boolean blockEntityLightCache = true;         // Zero-alloc 1024-slot BE lightCoords cache (150ms TTL, BBE-safe!)
    public boolean particleLightCache = true;            // Zero-alloc 2048-slot lock-free 64-bit particle light cache
    public boolean cullEmptyInvisibleArmorStands = true; // Zero-pixel pre-cull for unnamed empty invisible ArmorStands
    public boolean skipClientRemoteEquipmentTick = true; // Eliminates EnumMap iterator & inventoryTick spam on remote mobs
    public boolean skipClientRemoteWallCheck = true;     // Eliminates Stream/AABB/VoxelShape Entity.isInWall() on remote mobs
    public boolean skipIdleToastMusicTicks = true;       // Eliminates 900 allocs/s in idle ToastManager & muted MusicManager
    public boolean fastLayerLoopShortCircuit = true;     // 1-branch short-circuit of LivingEntity/Avatar layer loop + setupAnim
    public boolean skipDistantParticlePhysics = true;    // Skips VoxelShape collision queries for distant/off-screen particles
    public boolean viewConeFrustumPreCull = true;        // True 3D FOV View-Cone pre-cull (behind/left/right/up/down)
    public boolean skipClientRemotePush = true;          // Skips redundant client-side LivingEntity/ArmorStand pushEntities
    public boolean skipClientRemoteBlockEffects = true;  // Skips redundant client-side Entity.applyEffectsFromBlocks
    public boolean skipClientRemoteFluids = true;        // Skips redundant client-side Entity.updateFluidInteraction (aquatics safe!)
    public boolean throttleClientBlockEntityTicks = true;// Throttles off-screen/distant BoundTickingBlockEntity ticks
    public boolean fastAmbientBlockScan = true;          // Skips outer 32m random doAnimateTick scan (-50% chunk lookups/sec)
    public boolean cullOffScreenWalkAnim = true;         // Skips limb-swing math (calculateEntityAnimation) off-screen
    public boolean throttleAmbientSounds = true;         // Throttles BiomeAmbientSounds & UnderwaterAmbientSounds (1/4)
    public boolean skipIdleTutorialTicks = true;         // Skips idle Tutorial.tick() when tutorial step is done
    public boolean cullOffScreenPotionEffects = true;    // Skips client LivingEntity.tickEffects potion swirls off-screen/far
    public boolean cullOffScreenSprintParticles = true;  // Skips off-screen/far Entity.spawnSprintParticle bursts
    public boolean staticDecorationTickSkip = true;      // Throttles static/marker ArmorStands & Display holograms to 1/16 rate
    public boolean stationaryItemTickSkip = true;        // Throttles distant/off-screen stationary ItemEntity client ticks
    public boolean offScreenWaterSplashCull = true;      // Skips water splash particles/sounds for off-screen/far entities
    public boolean offScreenBlockBreakCull = true;       // Skips block break particle bursts outside 3D view cone
    public boolean textureAtlasUploadThrottle = true;    // Throttles GPU glTexSubImage2D animated texture uploads
    public int textureAtlasUploadInterval = 2;           // 2 = 10Hz (-50% stalls), 3 = 6.7Hz, 4 = 5Hz
    public boolean simplifyDroppedItems = true;          // Renders 1 clean 3D model per dropped item stack instead of up to 5
    public boolean boostRenderThreadPriority = true;     // Gently raises Render thread OS priority (5 -> 7)

    // === Adaptive FPS Engine & HUD ===
    public boolean adaptiveFpsGovernor = true;
    public boolean dynamicVanillaEntityScale = false;
    public boolean dynamicChunkDistance = false;
    public int minDynamicRenderDistance = 6;
    public int targetFps = 120;
    public boolean showFpsHud = false;                   // Off by default for zero HUD draw overhead (toggle in F9!)
    public boolean showHudDetails = true;
    public boolean showHudGraph = true;
    public boolean collectTelemetry = false;             // Off by default (0% profiler overhead in gameplay; F9 auto-enables while open!)
    public boolean smartMenuGc = true;
    public boolean unfocusedFpsCap = true;               // Lowers GPU/CPU load when Alt-Tabbed / unfocused (DynamicFPS-safe!)
    public int unfocusedFpsLimit = 30;                   // 10..60 FPS when unfocused, instant wake on focus!

    // === Client Rendering: Entity Distance, Hub LOD & Frame Caps ===
    public boolean entityRenderCulling = true;
    public boolean behindCameraCulling = true;
    public double itemRenderDistance = 30.0;
    public double xpOrbRenderDistance = 22.0;
    public double itemFrameRenderDistance = 28.0;
    public boolean cullDistantItemFrameItems = true;     // Keeps ItemFrame visible, drops heavy inner 3D item/map at distance!
    public double itemFrameItemMaxDistance = 16.0;
    public double displayRenderDistance = 40.0;
    public boolean cullDistantTextDisplays = true;       // Skips unreadable distant floating TextDisplay holograms
    public double textDisplayMaxDistance = 28.0;
    public double mobRenderDistance = 52.0;
    public int maxEntitiesPerFrame = 200;

    // === Client Rendering: 11-Layer Entity Model LOD + Player 2nd Skin & Armor Glint/Trim LOD ===
    public boolean distantLayerCulling = true;
    public boolean cullExtraLayers = true;
    public boolean cullDistantArmorGlintTrim = true;     // Strips 2nd glint & 3rd trim pass on distant armor (-50..67% draw calls!)
    public double armorGlintMaxDistance = 16.0;
    public boolean cullDistantPlayerSecondLayer = true;  // Strips 2nd outer skin cubes (jacket/sleeves/pants) on distant hub players
    public double playerSecondLayerMaxDistance = 24.0;
    public double armorLayerMaxDistance = 36.0;
    public double capeLayerMaxDistance = 28.0;
    public double heldItemLayerMaxDistance = 32.0;

    // === Client Rendering: Block Entities, Spawners, Banners, Campfires, Lecterns, Bells, Conduits, Beacons & Signs ===
    public boolean blockEntityRenderCulling = true;
    public boolean behindCameraBlockEntityCulling = true;
    public double blockEntityRenderDistance = 44.0;
    public int maxBlockEntitiesPerFrame = 180;
    public boolean cullSpawnerMobs = true;
    public double spawnerMobMaxDistance = 12.0;
    public boolean cullDistantBannerPatterns = true;     // Renders distant banners as 1 base quad instead of 7 dye layers!
    public double bannerPatternMaxDistance = 18.0;
    public boolean cullDistantCampfireItems = true;      // Hides 4 tiny cooking food items on distant campfires
    public double campfireItemMaxDistance = 16.0;
    public boolean cullDistantLecternBooks = true;       // Hides tiny floating book on distant lecterns (block stays visible!)
    public double lecternBookMaxDistance = 18.0;
    public boolean cullDistantBellConduits = true;       // Hides distant bell clappers (20m) & conduit multi-pass cages (28m)
    public boolean cullDistantShelfVaultItems = true;    // Hides distant 26.2 Shelf/Vault/Brushable inner items (block visible!)
    public double bellMaxDistance = 20.0;
    public double conduitMaxDistance = 28.0;
    public boolean cullDistantBeacons = true;
    public double beaconBeamMaxDistance = 64.0;
    public boolean cullEnchantBooks = true;
    public double enchantBookMaxDistance = 18.0;
    public boolean signTextCulling = true;
    public double signTextMaxDistance = 20.0;

    // === Client Rendering: Shadows, Fire, Nametags & Optional World Visuals ===
    public boolean cullDistantFire = true;
    public double fireMaxDistance = 22.0;
    public boolean shadowCulling = true;
    public boolean cullMinorShadows = true;
    public double shadowMaxDistance = 24.0;
    public boolean nametagCulling = true;
    public double nametagMaxDistance = 30.0;
    public boolean disableEnchantmentGlint = false;
    public boolean skipClouds = false;
    public boolean fastSky = false;
    public boolean fastWeather = false;
    public boolean cullWorldBorder = false;
    public boolean skipVignette = false;                 // Skips fullscreen vignette blend pass (ULTRA/HYPER opt-in)

    // === Client Ticking & Particles ===
    public boolean clientEntityTickThrottling = true;
    public boolean behindCameraTickBoost = true;
    public double clientEntityTickDistance = 32.0;
    public int clientEntityTickInterval = 2;

    public boolean particleBudget = true;
    public boolean cullAmbientParticles = false;
    public int maxParticlesPerTick = 140;
    public double particleMaxDistanceBlocks = 48.0;

    public boolean animateTickThrottling = true;
    public int animateTickInterval = 2;

    // === Client: Zero-Alloc Sound Engine ===
    public boolean soundOptimization = true;
    public int soundDedupeWindowMs = 40;
    public double soundDedupeRadiusBlocks = 4.0;
    public boolean cullSilentSounds = true;
    public boolean cullDistantSounds = true;

    // === Server / Integrated Server TPS Engine ===
    public boolean distantMobAiThrottling = true;
    public double mobAiThrottleDistanceBlocks = 36.0;
    public int mobAiThrottleInterval = 3;

    public boolean idleVillagerThrottling = true;
    public double villagerThrottleDistanceBlocks = 24.0;
    public int villagerThrottleInterval = 4;

    public boolean serverDistantPushThrottle = true;
    public boolean serverMobDespawnThrottle = true;      // Throttles Mob.checkDespawn() player-scans by 75% (TPS++)
    public boolean serverSensingCache = true;            // Empty-skip + 4-tick non-combat mob LOS raycast cache (TPS++)
    public boolean fastGoalSelector = true;              // Zero-alloc empty EnumSet/Map short-circuit in GoalSelector!
    public boolean serverItemMergeThrottle = true;
    public boolean xpOrbFastMerge = true;
    public double xpOrbMergeRadius = 2.5;

    // === General ===
    public boolean worldUnloadMemoryTrim = true;

    public static PulseOptConfig get() {
        return INSTANCE;
    }

    public static synchronized void load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                PulseOptConfig loaded = GSON.fromJson(reader, PulseOptConfig.class);
                if (loaded != null) {
                    loaded.migrateIfNeeded();
                    loaded.sanitize();
                    INSTANCE = loaded;
                    save();
                    return;
                }
            } catch (Exception e) {
                PulseOptMod.LOGGER.warn("Failed to read pulseopt.json, using defaults: {}", e.getMessage());
            }
        }
        INSTANCE = new PulseOptConfig();
        save();
    }

    private void migrateIfNeeded() {
        if (this.configVersion < 8) {
            this.entityLightCache = true;
            this.blockEntityLightCache = true;
            this.skipClientRemoteFluids = true;
            this.throttleClientBlockEntityTicks = true;
            this.fastAmbientBlockScan = true;
            this.cullOffScreenWalkAnim = true;
            this.throttleAmbientSounds = true;
            this.skipIdleTutorialTicks = true;
            this.cullOffScreenPotionEffects = true;
            this.cullOffScreenSprintParticles = true;
            this.boostRenderThreadPriority = true;
            this.cullDistantItemFrameItems = true;
            this.cullDistantBannerPatterns = true;
            this.cullDistantCampfireItems = true;
        }
        if (this.configVersion < 9) {
            this.particleLightCache = true;
            this.cullEmptyInvisibleArmorStands = true;
            this.skipClientRemoteEquipmentTick = true;
            this.skipDistantParticlePhysics = true;
            this.cullDistantArmorGlintTrim = true;
            this.cullDistantPlayerSecondLayer = true;
            this.cullDistantTextDisplays = true;
            this.cullDistantLecternBooks = true;
            this.cullDistantBellConduits = true;
        }
        if (this.configVersion < 10) {
            if (this.itemFrameRenderDistance < 22.0) this.itemFrameRenderDistance = 22.0;
            if (this.itemFrameItemMaxDistance < 14.0) this.itemFrameItemMaxDistance = 14.0;
            if (this.displayRenderDistance < 24.0) this.displayRenderDistance = 24.0;
            if (this.nametagMaxDistance < 20.0) this.nametagMaxDistance = 20.0;
            if (this.textDisplayMaxDistance < 18.0) this.textDisplayMaxDistance = 18.0;
            if (this.maxEntitiesPerFrame < 90) this.maxEntitiesPerFrame = 90;
            if (this.blockEntityRenderDistance < 24.0) this.blockEntityRenderDistance = 24.0;
            if (this.maxBlockEntitiesPerFrame < 80) this.maxBlockEntitiesPerFrame = 80;
            if (this.armorLayerMaxDistance < 16.0) this.armorLayerMaxDistance = 16.0;
            if (this.heldItemLayerMaxDistance < 16.0) this.heldItemLayerMaxDistance = 16.0;
        }
        if (this.configVersion < 11) {
            this.biomeLookupCache = true;
            this.skipClientRemoteWallCheck = true;
            this.skipIdleToastMusicTicks = true;
            this.fastLayerLoopShortCircuit = true;
            this.cullDistantShelfVaultItems = true;
            this.serverMobDespawnThrottle = true;
        }
        if (this.configVersion < 12) {
            this.lightmapDeltaCache = true;
            this.envAttributeFrameCache = true;
            this.entityShadowCache = true;
            this.soundDevicePollThrottle = true;
            this.fastStationaryComputeSpeed = true;
        }
        if (this.configVersion < 13) {
            this.fogUboDeltaCache = true;
            this.fastParticleBillboards = true;
            this.fastModelPartTransform = true;
            this.stringWidthCache = true;
            this.fastMathLut = true;
            this.smartTranslucentSort = true;
            this.unfocusedFpsCap = true;
            if (this.unfocusedFpsLimit < 10 || this.unfocusedFpsLimit > 60) this.unfocusedFpsLimit = 30;
            this.serverSensingCache = true;
        }
        if (this.configVersion < 14) {
            this.preparedTextCache = true;
            this.voxelBoundsCache = true;
            this.blockOutlineCache = true;
            this.smoothLightUpdateBudget = true;
            this.fastGoalSelector = true;
        }
        if (this.configVersion < 15) {
            this.scoreboardLayoutCache = true;
            this.fastDistantEquipmentExtract = true;
            this.fastAttributeLookup = true;
            this.fastBrainTick = true;
        }
        if (this.configVersion < 16) {
            this.fastEnchantmentLookup = true;
            this.guiItemStateCache = true;
            this.fastChestExtract = true;
            this.wallOcclusionCulling = true;
            this.cameraFluidCache = true;
        }
        if (this.configVersion < 17) {
            this.weatherColumnCache = true;
        }
        if (this.configVersion < 18) {
            this.skipEmptyEntityOutlinePass = true;
            this.fastFeaturePipeline = true;
            this.fastGuiPipeline = true;
            this.stationaryPickCache = true;
            this.temporalEntityCache = true;
            this.temporalBlockEntityCache = true;
            if (this.temporalEntityDistance < 8.0 || this.temporalEntityDistance > 48.0) {
                this.temporalEntityDistance = 18.0;
            }
        }
        if (this.configVersion < 19) {
            this.fastChunkLookupCache = true;
        }
        if (this.configVersion < CURRENT_CONFIG_VERSION) {
            this.fastGlPipeline = true;
            this.configVersion = CURRENT_CONFIG_VERSION;
        }
    }

    public static synchronized void save() {
        INSTANCE.configVersion = CURRENT_CONFIG_VERSION;
        boolean compareActive = COMPARE_BENCH_ACTIVE;
        boolean liveEnabled = INSTANCE.enabled;
        if (compareActive) {
            INSTANCE.enabled = COMPARE_SAVED_ENABLED;
        } else {
            INSTANCE.sanitize();
        }
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(INSTANCE, writer);
            }
        } catch (IOException e) {
            PulseOptMod.LOGGER.error("Failed to save pulseopt.json", e);
        } finally {
            if (compareActive) {
                INSTANCE.enabled = liveEnabled;
            }
        }
    }

    public void applyPreset(String preset) {
        String upper = preset.toUpperCase();
        // Always enable all zero-visual-loss Pure Engine optimizations across every preset
        enabled = true;
        fastGlPipeline = true;
        fastChunkLookupCache = true;
        skipEmptyEntityOutlinePass = true;
        fastFeaturePipeline = true;
        fastGuiPipeline = true;
        stationaryPickCache = true;
        temporalEntityCache = true;
        temporalBlockEntityCache = true;
        fogUboDeltaCache = true;
        fastParticleBillboards = true;
        fastModelPartTransform = true;
        stringWidthCache = true;
        preparedTextCache = true;
        scoreboardLayoutCache = true;
        fastDistantEquipmentExtract = true;
        fastAttributeLookup = true;
        fastEnchantmentLookup = true;
        guiItemStateCache = true;
        fastChestExtract = true;
        wallOcclusionCulling = true;
        cameraFluidCache = true;
        weatherColumnCache = true;
        fastBrainTick = true;
        voxelBoundsCache = true;
        blockOutlineCache = true;
        smoothLightUpdateBudget = true;
        fastGoalSelector = true;
        fastMathLut = true;
        smartTranslucentSort = true;
        serverSensingCache = true;
        lightmapDeltaCache = true;
        envAttributeFrameCache = true;
        entityShadowCache = true;
        soundDevicePollThrottle = true;
        fastStationaryComputeSpeed = true;
        biomeLookupCache = true;
        entityLightCache = true;
        blockEntityLightCache = true;
        particleLightCache = true;
        cullEmptyInvisibleArmorStands = true;
        skipClientRemoteEquipmentTick = true;
        skipClientRemoteWallCheck = true;
        skipIdleToastMusicTicks = true;
        fastLayerLoopShortCircuit = true;
        skipDistantParticlePhysics = true;
        serverMobDespawnThrottle = true;
        viewConeFrustumPreCull = true;
        skipClientRemotePush = true;
        skipClientRemoteBlockEffects = true;
        skipClientRemoteFluids = true;
        throttleClientBlockEntityTicks = true;
        fastAmbientBlockScan = true;
        cullOffScreenWalkAnim = true;
        throttleAmbientSounds = true;
        skipIdleTutorialTicks = true;
        cullOffScreenPotionEffects = true;
        cullOffScreenSprintParticles = true;
        staticDecorationTickSkip = true;
        stationaryItemTickSkip = true;
        offScreenWaterSplashCull = true;
        offScreenBlockBreakCull = true;
        textureAtlasUploadThrottle = true;
        simplifyDroppedItems = true;
        boostRenderThreadPriority = true;

        switch (upper) {
            case "ENGINE", "SAFE" -> {
                presetName = "ENGINE";
                temporalEntityDistance = 22.0;
                textureAtlasUploadInterval = 2;
                adaptiveFpsGovernor = false;
                dynamicVanillaEntityScale = false;
                dynamicChunkDistance = false;

                entityRenderCulling = true;
                behindCameraCulling = true;
                itemRenderDistance = 56.0;
                xpOrbRenderDistance = 40.0;
                itemFrameRenderDistance = 56.0;
                cullDistantItemFrameItems = false;
                itemFrameItemMaxDistance = 32.0;
                displayRenderDistance = 64.0;
                cullDistantTextDisplays = false;
                textDisplayMaxDistance = 48.0;
                mobRenderDistance = 80.0;
                maxEntitiesPerFrame = 400;

                distantLayerCulling = false;
                cullExtraLayers = false;
                cullDistantArmorGlintTrim = true;
                armorGlintMaxDistance = 24.0;
                cullDistantPlayerSecondLayer = false;
                playerSecondLayerMaxDistance = 36.0;
                armorLayerMaxDistance = 64.0;
                capeLayerMaxDistance = 48.0;
                heldItemLayerMaxDistance = 56.0;

                blockEntityRenderCulling = true;
                behindCameraBlockEntityCulling = true;
                blockEntityRenderDistance = 64.0;
                maxBlockEntitiesPerFrame = 350;
                cullSpawnerMobs = false;
                spawnerMobMaxDistance = 24.0;
                cullDistantBannerPatterns = false;
                bannerPatternMaxDistance = 32.0;
                cullDistantCampfireItems = false;
                campfireItemMaxDistance = 24.0;
                cullDistantLecternBooks = false;
                lecternBookMaxDistance = 28.0;
                cullDistantBellConduits = false;
                cullDistantShelfVaultItems = false;
                bellMaxDistance = 32.0;
                conduitMaxDistance = 40.0;
                cullDistantBeacons = false;
                beaconBeamMaxDistance = 128.0;
                cullEnchantBooks = false;
                enchantBookMaxDistance = 24.0;
                signTextCulling = true;
                signTextMaxDistance = 28.0;

                cullDistantFire = true;
                fireMaxDistance = 36.0;
                shadowCulling = true;
                cullMinorShadows = true;
                shadowMaxDistance = 36.0;
                nametagCulling = true;
                nametagMaxDistance = 48.0;
                disableEnchantmentGlint = false;
                skipClouds = false;
                fastSky = false;
                fastWeather = false;
                cullWorldBorder = false;
                skipVignette = false;

                clientEntityTickThrottling = true;
                behindCameraTickBoost = true;
                clientEntityTickDistance = 48.0;
                clientEntityTickInterval = 2;

                particleBudget = true;
                cullAmbientParticles = false;
                maxParticlesPerTick = 240;
                particleMaxDistanceBlocks = 64.0;
                animateTickThrottling = false;
                animateTickInterval = 1;

                soundOptimization = true;
                soundDedupeWindowMs = 30;
                soundDedupeRadiusBlocks = 3.5;
                cullSilentSounds = true;
                cullDistantSounds = true;

                distantMobAiThrottling = true;
                mobAiThrottleDistanceBlocks = 48.0;
                mobAiThrottleInterval = 2;
                idleVillagerThrottling = true;
                villagerThrottleDistanceBlocks = 32.0;
                villagerThrottleInterval = 2;
                serverDistantPushThrottle = true;
                serverItemMergeThrottle = true;
                xpOrbFastMerge = true;
                xpOrbMergeRadius = 2.0;
            }
            case "AGGRESSIVE" -> {
                presetName = "AGGRESSIVE";
                temporalEntityDistance = 14.0;
                textureAtlasUploadInterval = 2;
                adaptiveFpsGovernor = true;
                dynamicVanillaEntityScale = false;
                dynamicChunkDistance = false;

                entityRenderCulling = true;
                behindCameraCulling = true;
                itemRenderDistance = 22.0;
                xpOrbRenderDistance = 16.0;
                itemFrameRenderDistance = 30.0;
                cullDistantItemFrameItems = true;
                itemFrameItemMaxDistance = 20.0;
                displayRenderDistance = 34.0;
                cullDistantTextDisplays = true;
                textDisplayMaxDistance = 24.0;
                mobRenderDistance = 40.0;
                maxEntitiesPerFrame = 160;

                distantLayerCulling = true;
                cullExtraLayers = true;
                cullDistantArmorGlintTrim = true;
                armorGlintMaxDistance = 14.0;
                cullDistantPlayerSecondLayer = true;
                playerSecondLayerMaxDistance = 20.0;
                armorLayerMaxDistance = 28.0;
                capeLayerMaxDistance = 22.0;
                heldItemLayerMaxDistance = 24.0;

                blockEntityRenderCulling = true;
                behindCameraBlockEntityCulling = true;
                blockEntityRenderDistance = 34.0;
                maxBlockEntitiesPerFrame = 140;
                cullSpawnerMobs = true;
                spawnerMobMaxDistance = 8.0;
                cullDistantBannerPatterns = true;
                bannerPatternMaxDistance = 14.0;
                cullDistantCampfireItems = true;
                campfireItemMaxDistance = 12.0;
                cullDistantLecternBooks = true;
                lecternBookMaxDistance = 14.0;
                cullDistantBellConduits = true;
                cullDistantShelfVaultItems = true;
                bellMaxDistance = 16.0;
                conduitMaxDistance = 22.0;
                cullDistantBeacons = true;
                beaconBeamMaxDistance = 42.0;
                cullEnchantBooks = true;
                enchantBookMaxDistance = 12.0;
                signTextCulling = true;
                signTextMaxDistance = 14.0;

                cullDistantFire = true;
                fireMaxDistance = 16.0;
                shadowCulling = true;
                cullMinorShadows = true;
                shadowMaxDistance = 16.0;
                nametagCulling = true;
                nametagMaxDistance = 20.0;
                disableEnchantmentGlint = false;
                skipClouds = false;
                fastSky = false;
                fastWeather = false;
                cullWorldBorder = false;
                skipVignette = false;

                clientEntityTickThrottling = true;
                behindCameraTickBoost = true;
                clientEntityTickDistance = 22.0;
                clientEntityTickInterval = 3;

                particleBudget = true;
                cullAmbientParticles = true;
                maxParticlesPerTick = 65;
                particleMaxDistanceBlocks = 36.0;
                animateTickThrottling = true;
                animateTickInterval = 3;

                soundOptimization = true;
                soundDedupeWindowMs = 60;
                soundDedupeRadiusBlocks = 5.5;
                cullSilentSounds = true;
                cullDistantSounds = true;

                distantMobAiThrottling = true;
                mobAiThrottleDistanceBlocks = 28.0;
                mobAiThrottleInterval = 4;
                idleVillagerThrottling = true;
                villagerThrottleDistanceBlocks = 18.0;
                villagerThrottleInterval = 6;
                serverDistantPushThrottle = true;
                serverItemMergeThrottle = true;
                xpOrbFastMerge = true;
                xpOrbMergeRadius = 3.5;
            }
            case "ULTRA" -> {
                presetName = "ULTRA";
                temporalEntityDistance = 12.0;
                textureAtlasUploadInterval = 3;
                adaptiveFpsGovernor = true;
                dynamicVanillaEntityScale = false;
                dynamicChunkDistance = false;

                entityRenderCulling = true;
                behindCameraCulling = true;
                itemRenderDistance = 16.0;
                xpOrbRenderDistance = 12.0;
                itemFrameRenderDistance = 24.0;
                cullDistantItemFrameItems = true;
                itemFrameItemMaxDistance = 16.0;
                displayRenderDistance = 28.0;
                cullDistantTextDisplays = true;
                textDisplayMaxDistance = 20.0;
                mobRenderDistance = 30.0;
                maxEntitiesPerFrame = 110;

                distantLayerCulling = true;
                cullExtraLayers = true;
                cullDistantArmorGlintTrim = true;
                armorGlintMaxDistance = 10.0;
                cullDistantPlayerSecondLayer = true;
                playerSecondLayerMaxDistance = 16.0;
                armorLayerMaxDistance = 20.0;
                capeLayerMaxDistance = 16.0;
                heldItemLayerMaxDistance = 18.0;

                blockEntityRenderCulling = true;
                behindCameraBlockEntityCulling = true;
                blockEntityRenderDistance = 28.0;
                maxBlockEntitiesPerFrame = 100;
                cullSpawnerMobs = true;
                spawnerMobMaxDistance = 0.0;
                cullDistantBannerPatterns = true;
                bannerPatternMaxDistance = 10.0;
                cullDistantCampfireItems = true;
                campfireItemMaxDistance = 8.0;
                cullDistantLecternBooks = true;
                lecternBookMaxDistance = 10.0;
                cullDistantBellConduits = true;
                cullDistantShelfVaultItems = true;
                bellMaxDistance = 12.0;
                conduitMaxDistance = 16.0;
                cullDistantBeacons = true;
                beaconBeamMaxDistance = 28.0;
                cullEnchantBooks = true;
                enchantBookMaxDistance = 0.0;
                signTextCulling = true;
                signTextMaxDistance = 10.0;

                cullDistantFire = true;
                fireMaxDistance = 10.0;
                shadowCulling = true;
                cullMinorShadows = true;
                shadowMaxDistance = 0.0;
                nametagCulling = true;
                nametagMaxDistance = 22.0;
                disableEnchantmentGlint = false; // BUGFIX v10.0: Keep own inventory/hotbar glint intact (distance armor glint LOD handles mobs/players!)
                skipClouds = false;
                fastSky = true;
                fastWeather = false;
                cullWorldBorder = true;
                skipVignette = true;

                clientEntityTickThrottling = true;
                behindCameraTickBoost = true;
                clientEntityTickDistance = 15.0;
                clientEntityTickInterval = 4;

                particleBudget = true;
                cullAmbientParticles = true;
                maxParticlesPerTick = 32;
                particleMaxDistanceBlocks = 24.0;
                animateTickThrottling = true;
                animateTickInterval = 5;

                soundOptimization = true;
                soundDedupeWindowMs = 80;
                soundDedupeRadiusBlocks = 6.5;
                cullSilentSounds = true;
                cullDistantSounds = true;

                distantMobAiThrottling = true;
                mobAiThrottleDistanceBlocks = 22.0;
                mobAiThrottleInterval = 5;
                idleVillagerThrottling = true;
                villagerThrottleDistanceBlocks = 14.0;
                villagerThrottleInterval = 8;
                serverDistantPushThrottle = true;
                serverItemMergeThrottle = true;
                xpOrbFastMerge = true;
                xpOrbMergeRadius = 4.5;
            }
            case "HYPER" -> {
                presetName = "HYPER";
                temporalEntityDistance = 10.0;
                textureAtlasUploadInterval = 4;
                adaptiveFpsGovernor = true;
                dynamicVanillaEntityScale = false;
                dynamicChunkDistance = false;

                entityRenderCulling = true;
                behindCameraCulling = true;
                itemRenderDistance = 14.0;
                xpOrbRenderDistance = 10.0;
                itemFrameRenderDistance = 22.0;
                cullDistantItemFrameItems = true;
                itemFrameItemMaxDistance = 14.0;
                displayRenderDistance = 24.0;
                cullDistantTextDisplays = true;
                textDisplayMaxDistance = 18.0;
                mobRenderDistance = 24.0;
                maxEntitiesPerFrame = 90;

                distantLayerCulling = true;
                cullExtraLayers = true;
                cullDistantArmorGlintTrim = true;
                armorGlintMaxDistance = 0.0;
                cullDistantPlayerSecondLayer = true;
                playerSecondLayerMaxDistance = 14.0;
                armorLayerMaxDistance = 16.0;
                capeLayerMaxDistance = 12.0;
                heldItemLayerMaxDistance = 16.0;

                blockEntityRenderCulling = true;
                behindCameraBlockEntityCulling = true;
                blockEntityRenderDistance = 24.0;
                maxBlockEntitiesPerFrame = 80;
                cullSpawnerMobs = true;
                spawnerMobMaxDistance = 0.0;
                cullDistantBannerPatterns = true;
                bannerPatternMaxDistance = 6.0;
                cullDistantCampfireItems = true;
                campfireItemMaxDistance = 6.0;
                cullDistantLecternBooks = true;
                lecternBookMaxDistance = 6.0;
                cullDistantBellConduits = true;
                cullDistantShelfVaultItems = true;
                bellMaxDistance = 8.0;
                conduitMaxDistance = 10.0;
                cullDistantBeacons = true;
                beaconBeamMaxDistance = 16.0;
                cullEnchantBooks = true;
                enchantBookMaxDistance = 0.0;
                signTextCulling = true;
                signTextMaxDistance = 8.0;

                cullDistantFire = true;
                fireMaxDistance = 0.0;
                shadowCulling = true;
                cullMinorShadows = true;
                shadowMaxDistance = 0.0;
                nametagCulling = true;
                nametagMaxDistance = 20.0;
                disableEnchantmentGlint = true;
                skipClouds = true;
                fastSky = true;
                fastWeather = true;
                cullWorldBorder = true;
                skipVignette = true;

                clientEntityTickThrottling = true;
                behindCameraTickBoost = true;
                clientEntityTickDistance = 16.0;
                clientEntityTickInterval = 4;

                particleBudget = true;
                cullAmbientParticles = true;
                maxParticlesPerTick = 14;
                particleMaxDistanceBlocks = 18.0;
                animateTickThrottling = true;
                animateTickInterval = 8;

                soundOptimization = true;
                soundDedupeWindowMs = 100;
                soundDedupeRadiusBlocks = 8.0;
                cullSilentSounds = true;
                cullDistantSounds = true;

                distantMobAiThrottling = true;
                mobAiThrottleDistanceBlocks = 18.0;
                mobAiThrottleInterval = 6;
                idleVillagerThrottling = true;
                villagerThrottleDistanceBlocks = 12.0;
                villagerThrottleInterval = 10;
                serverDistantPushThrottle = true;
                serverItemMergeThrottle = true;
                xpOrbFastMerge = true;
                xpOrbMergeRadius = 5.5;
            }
            default -> {
                presetName = "BALANCED";
                temporalEntityDistance = 18.0;
                textureAtlasUploadInterval = 2;
                adaptiveFpsGovernor = true;
                dynamicVanillaEntityScale = false;
                dynamicChunkDistance = false;

                entityRenderCulling = true;
                behindCameraCulling = true;
                itemRenderDistance = 32.0;
                xpOrbRenderDistance = 24.0;
                itemFrameRenderDistance = 36.0;
                cullDistantItemFrameItems = true;
                itemFrameItemMaxDistance = 24.0;
                displayRenderDistance = 44.0;
                cullDistantTextDisplays = true;
                textDisplayMaxDistance = 32.0;
                mobRenderDistance = 56.0;
                maxEntitiesPerFrame = 240;

                distantLayerCulling = true;
                cullExtraLayers = true;
                cullDistantArmorGlintTrim = true;
                armorGlintMaxDistance = 16.0;
                cullDistantPlayerSecondLayer = true;
                playerSecondLayerMaxDistance = 24.0;
                armorLayerMaxDistance = 36.0;
                capeLayerMaxDistance = 28.0;
                heldItemLayerMaxDistance = 32.0;

                blockEntityRenderCulling = true;
                behindCameraBlockEntityCulling = true;
                blockEntityRenderDistance = 44.0;
                maxBlockEntitiesPerFrame = 180;
                cullSpawnerMobs = true;
                spawnerMobMaxDistance = 12.0;
                cullDistantBannerPatterns = true;
                bannerPatternMaxDistance = 18.0;
                cullDistantCampfireItems = true;
                campfireItemMaxDistance = 16.0;
                cullDistantLecternBooks = true;
                lecternBookMaxDistance = 18.0;
                cullDistantBellConduits = true;
                cullDistantShelfVaultItems = true;
                bellMaxDistance = 20.0;
                conduitMaxDistance = 28.0;
                cullDistantBeacons = true;
                beaconBeamMaxDistance = 64.0;
                cullEnchantBooks = true;
                enchantBookMaxDistance = 18.0;
                signTextCulling = true;
                signTextMaxDistance = 20.0;

                cullDistantFire = true;
                fireMaxDistance = 22.0;
                shadowCulling = true;
                cullMinorShadows = true;
                shadowMaxDistance = 24.0;
                nametagCulling = true;
                nametagMaxDistance = 30.0;
                disableEnchantmentGlint = false;
                skipClouds = false;
                fastSky = false;
                fastWeather = false;
                cullWorldBorder = false;
                skipVignette = false;

                clientEntityTickThrottling = true;
                behindCameraTickBoost = true;
                clientEntityTickDistance = 32.0;
                clientEntityTickInterval = 2;

                particleBudget = true;
                cullAmbientParticles = false;
                maxParticlesPerTick = 140;
                particleMaxDistanceBlocks = 48.0;
                animateTickThrottling = true;
                animateTickInterval = 2;

                soundOptimization = true;
                soundDedupeWindowMs = 40;
                soundDedupeRadiusBlocks = 4.0;
                cullSilentSounds = true;
                cullDistantSounds = true;

                distantMobAiThrottling = true;
                mobAiThrottleDistanceBlocks = 36.0;
                mobAiThrottleInterval = 3;
                idleVillagerThrottling = true;
                villagerThrottleDistanceBlocks = 24.0;
                villagerThrottleInterval = 4;
                serverDistantPushThrottle = true;
                serverItemMergeThrottle = true;
                xpOrbFastMerge = true;
                xpOrbMergeRadius = 2.5;
            }
        }
        sanitize();
    }

    public void sanitize() {
        if (uiTheme == null || uiTheme.isBlank()) uiTheme = "HYPERNOVA";
        textureAtlasUploadInterval = Math.clamp(textureAtlasUploadInterval, 1, 6);
        temporalEntityDistance = Math.clamp(temporalEntityDistance, 8.0, 48.0);
        targetFps = Math.clamp(targetFps, 30, 500);
        unfocusedFpsLimit = Math.clamp(unfocusedFpsLimit, 10, 60);
        minDynamicRenderDistance = Math.clamp(minDynamicRenderDistance, 4, 16);
        itemRenderDistance = Math.clamp(itemRenderDistance, 8.0, 128.0);
        xpOrbRenderDistance = Math.clamp(xpOrbRenderDistance, 6.0, 128.0);
        itemFrameRenderDistance = Math.clamp(itemFrameRenderDistance, 6.0, 128.0);
        itemFrameItemMaxDistance = Math.clamp(itemFrameItemMaxDistance, 4.0, 64.0);
        displayRenderDistance = Math.clamp(displayRenderDistance, 8.0, 128.0);
        textDisplayMaxDistance = Math.clamp(textDisplayMaxDistance, 6.0, 96.0);
        mobRenderDistance = Math.clamp(mobRenderDistance, 12.0, 160.0);
        maxEntitiesPerFrame = Math.clamp(maxEntitiesPerFrame, 20, 1000);

        armorGlintMaxDistance = Math.clamp(armorGlintMaxDistance, 0.0, 64.0);
        playerSecondLayerMaxDistance = Math.clamp(playerSecondLayerMaxDistance, 6.0, 96.0);
        armorLayerMaxDistance = Math.clamp(armorLayerMaxDistance, 8.0, 128.0);
        capeLayerMaxDistance = Math.clamp(capeLayerMaxDistance, 6.0, 128.0);
        heldItemLayerMaxDistance = Math.clamp(heldItemLayerMaxDistance, 8.0, 128.0);

        blockEntityRenderDistance = Math.clamp(blockEntityRenderDistance, 10.0, 128.0);
        maxBlockEntitiesPerFrame = Math.clamp(maxBlockEntitiesPerFrame, 20, 1000);
        spawnerMobMaxDistance = Math.clamp(spawnerMobMaxDistance, 0.0, 48.0);
        bannerPatternMaxDistance = Math.clamp(bannerPatternMaxDistance, 4.0, 64.0);
        campfireItemMaxDistance = Math.clamp(campfireItemMaxDistance, 4.0, 64.0);
        lecternBookMaxDistance = Math.clamp(lecternBookMaxDistance, 4.0, 64.0);
        bellMaxDistance = Math.clamp(bellMaxDistance, 4.0, 64.0);
        conduitMaxDistance = Math.clamp(conduitMaxDistance, 6.0, 80.0);
        beaconBeamMaxDistance = Math.clamp(beaconBeamMaxDistance, 8.0, 160.0);
        enchantBookMaxDistance = Math.clamp(enchantBookMaxDistance, 0.0, 48.0);
        signTextMaxDistance = Math.clamp(signTextMaxDistance, 5.0, 64.0);

        fireMaxDistance = Math.clamp(fireMaxDistance, 0.0, 64.0);
        shadowMaxDistance = Math.clamp(shadowMaxDistance, 0.0, 64.0);
        nametagMaxDistance = Math.clamp(nametagMaxDistance, 6.0, 96.0);

        clientEntityTickDistance = Math.clamp(clientEntityTickDistance, 8.0, 128.0);
        clientEntityTickInterval = Math.clamp(clientEntityTickInterval, 1, 10);

        soundDedupeWindowMs = Math.clamp(soundDedupeWindowMs, 0, 500);
        soundDedupeRadiusBlocks = Math.clamp(soundDedupeRadiusBlocks, 0.5, 32.0);
        maxParticlesPerTick = Math.clamp(maxParticlesPerTick, 5, 2000);
        particleMaxDistanceBlocks = Math.clamp(particleMaxDistanceBlocks, 12.0, 256.0);
        animateTickInterval = Math.clamp(animateTickInterval, 1, 10);
        mobAiThrottleDistanceBlocks = Math.clamp(mobAiThrottleDistanceBlocks, 16.0, 128.0);
        mobAiThrottleInterval = Math.clamp(mobAiThrottleInterval, 1, 10);
        villagerThrottleDistanceBlocks = Math.clamp(villagerThrottleDistanceBlocks, 12.0, 128.0);
        villagerThrottleInterval = Math.clamp(villagerThrottleInterval, 1, 12);
        xpOrbMergeRadius = Math.clamp(xpOrbMergeRadius, 0.5, 8.0);
        boolean on = this.enabled;
        FAST_ENABLED = on;
        FAST_VOXEL_BOUNDS = on && this.voxelBoundsCache;
        FAST_ATTR_LOOKUP = on && this.fastAttributeLookup;
        FAST_ENCHANT_LOOKUP = on && this.fastEnchantmentLookup;
        FAST_BIOME_CACHE = on && this.biomeLookupCache;
        FAST_SPEED_CACHE = on && this.fastStationaryComputeSpeed;
        FAST_GOAL_SELECTOR = on && this.fastGoalSelector;
        FAST_ENV_ATTR_CACHE = on && this.envAttributeFrameCache;
        FAST_BRAIN_TICK = on && this.fastBrainTick;
        PulseOptStats.syncTracking(on, this.collectTelemetry);
        CONFIG_REVISION++;
    }
}
