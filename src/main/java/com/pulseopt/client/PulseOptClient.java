package com.pulseopt.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.pulseopt.PulseOptMod;
import com.pulseopt.compat.PulseOptMixinPlugin;
import com.pulseopt.config.PulseOptConfig;
import com.pulseopt.stats.PulseOptStats;
import com.pulseopt.util.BiomeLookupCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

public final class PulseOptClient implements ClientModInitializer {
    private static KeyMapping openMenuKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(PulseOptMod.MOD_ID, "main")
        );
        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pulseopt.open_menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F9,
                category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                client.gui.setScreen(new PulseOptScreen(null));
            }
        });

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(PulseOptMod.MOD_ID, "fps_hud"),
                PulseOptHud::render
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            LightCache.clearAll();
            EntityShadowCache.clearAll();
            StringWidthCache.invalidateAll();
            StringVisualOrderCache.clearNow();
            PreparedTextCache.clearNow();
            ComponentWrapHelper.clearNow();
            XpOrbQuadPool.clearNow();
            WorldTextPrepareCache.clearNow();
            BlockTintFastCache.clearNow();
            GuiItemStateCache.clearNow();
            GroundItemStateCache.clearNow();
            WeatherColumnCache.clearNow();
            WallOcclusionCuller.clearNow();
            BlockEntityStateCache.clearNow();
            DistantEntityStateCache.clearNow();
            BiomeLookupCache.invalidateAll();
            if (PulseOptConfig.get().worldUnloadMemoryTrim) {
                SoundDedupeCache.clear();
                AdaptiveFpsGovernor.reset();
            } else {
                AdaptiveFpsGovernor.restoreVanillaSettings(client);
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommands.literal("pulseopt")
                    .executes(ctx -> {
                        sendStatus(ctx.getSource()::sendFeedback);
                        return 1;
                    })
                    .then(ClientCommands.literal("status").executes(ctx -> {
                        sendStatus(ctx.getSource()::sendFeedback);
                        return 1;
                    }))
                    .then(ClientCommands.literal("stats").executes(ctx -> {
                        sendStats(ctx.getSource()::sendFeedback);
                        return 1;
                    }))
                    .then(ClientCommands.literal("reset").executes(ctx -> {
                        PulseOptStats.reset();
                        ctx.getSource().sendFeedback(Component.literal("[PulseOpt] Статистика сброшена.")
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                    }))
                    .then(ClientCommands.literal("reload").executes(ctx -> {
                        PulseOptConfig.load();
                        ctx.getSource().sendFeedback(Component.literal("[PulseOpt] Конфиг перезагружен (пресет: "
                                        + PulseOptConfig.get().presetName + ").")
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                    }))
                    .then(ClientCommands.literal("gui").executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> mc.gui.setScreen(new PulseOptScreen(null)));
                        return 1;
                    }))
                    .then(ClientCommands.literal("gc").executes(ctx -> {
                        Runtime rt = Runtime.getRuntime();
                        long beforeMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
                        SoundDedupeCache.clear();
                        LightCache.clearAll();
                        EntityShadowCache.clearAll();
                        StringWidthCache.invalidateAll();
                        StringVisualOrderCache.clearNow();
                        PreparedTextCache.clearNow();
                        ComponentWrapHelper.clearNow();
                        XpOrbQuadPool.clearNow();
                        WorldTextPrepareCache.clearNow();
                        BlockTintFastCache.clearNow();
                        GuiItemStateCache.clearNow();
                        GroundItemStateCache.clearNow();
                        WeatherColumnCache.clearNow();
                        WallOcclusionCuller.clearNow();
                        BlockEntityStateCache.clearNow();
                        DistantEntityStateCache.clearNow();
                        BiomeLookupCache.invalidateAll();
                        System.gc();
                        long afterMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
                        ctx.getSource().sendFeedback(Component.literal(
                                        "[PulseOpt] RAM и кэши очищены: " + beforeMb + " МБ -> " + afterMb + " МБ")
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                    }))
                    .then(ClientCommands.literal("compare").executes(ctx -> {
                        AdaptiveFpsGovernor.startCompareBenchmark();
                        ctx.getSource().sendFeedback(Component.literal(
                                        "[PulseOpt A/B] Запущено сравнение: 5с БЕЗ PulseOpt -> 5с С PulseOpt (не двигайтесь)...")
                                .withStyle(ChatFormatting.GOLD));
                        return 1;
                    }))
                    .then(ClientCommands.literal("theme")
                            .then(ClientCommands.argument("name", StringArgumentType.word())
                                    .suggests((ctx, builder) -> {
                                        for (PulseOptTheme t : PulseOptTheme.values()) {
                                            builder.suggest(t.id.toLowerCase());
                                        }
                                        return builder.buildFuture();
                                    })
                                    .executes(ctx -> {
                                        PulseOptTheme t = PulseOptTheme.byId(StringArgumentType.getString(ctx, "name"));
                                        PulseOptConfig.get().uiTheme = t.id;
                                        PulseOptConfig.save();
                                        ctx.getSource().sendFeedback(Component.literal("[PulseOpt] Тема интерфейса: " + t.id)
                                                .withStyle(ChatFormatting.AQUA));
                                        return 1;
                                    })))
                    .then(ClientCommands.literal("bench")
                            .executes(ctx -> startBench(ctx.getSource()::sendFeedback, 10))
                            .then(ClientCommands.argument("seconds", IntegerArgumentType.integer(3, 60))
                                    .executes(ctx -> startBench(
                                            ctx.getSource()::sendFeedback,
                                            IntegerArgumentType.getInteger(ctx, "seconds")
                                    ))))
                    .then(ClientCommands.literal("preset")
                            .then(ClientCommands.literal("engine").executes(ctx -> applyPreset(ctx.getSource()::sendFeedback, "ENGINE")))
                            .then(ClientCommands.literal("balanced").executes(ctx -> applyPreset(ctx.getSource()::sendFeedback, "BALANCED")))
                            .then(ClientCommands.literal("aggressive").executes(ctx -> applyPreset(ctx.getSource()::sendFeedback, "AGGRESSIVE")))
                            .then(ClientCommands.literal("ultra").executes(ctx -> applyPreset(ctx.getSource()::sendFeedback, "ULTRA")))
                            .then(ClientCommands.literal("hyper").executes(ctx -> applyPreset(ctx.getSource()::sendFeedback, "HYPER"))))
                    .then(ClientCommands.literal("toggle")
                            .then(ClientCommands.argument("module", StringArgumentType.word())
                                    .suggests((ctx, builder) -> {
                                        for (String name : List.of(
                                                "all", "glpipe", "chunkcache", "outlinepass", "featurepipe", "guipipe", "pickcache",
                                                "temporalent", "temporalbe",
                                                "fogubo", "partquad", "modelpart", "fontwidth", "textcache",
                                                "scoreboard", "equipextract", "attrlookup", "enchant", "guiitems",
                                                "fastchest", "wallcull", "camfluid", "weathercache", "braintick",
                                                "voxelbounds", "outlinecache", "lightbudget", "fastmath", "goalselector",
                                                "translucentsort", "unfocusedcap", "vignette", "sensing",
                                                "lightmap", "envcache", "shadowcache", "audiopoll", "speedalloc",
                                                "biome", "entlight", "belight", "partlight", "emptyarmorstands",
                                                "equiptick", "wallcheck", "toastmusic", "layerloop", "partphys",
                                                "armorglint", "playerskin", "textdisplays", "lecterns", "bellconduit",
                                                "shelfvault", "viewcone", "remotepush", "blockeffects",
                                                "fluids", "beticks", "ambientscan", "walkanim", "ambientsounds",
                                                "tutorial", "potions", "sprint", "staticdecor", "itemticks",
                                                "texupload", "items", "itemframeitems", "banners", "campfires",
                                                "splash", "blockbreak", "priority", "turbo", "autord", "hud",
                                                "graph", "telemetry", "entities", "layers", "extralayers", "blockentities",
                                                "spawners", "beacons", "enchantbooks", "signtext", "fire",
                                                "shadows", "nametags", "glint", "clouds", "sky", "weather",
                                                "border", "clientticks", "ambientparticles", "particles",
                                                "sound", "animate", "mobai", "mobdespawn", "villager", "xp")) {
                                            builder.suggest(name);
                                        }
                                        return builder.buildFuture();
                                    })
                                    .executes(ctx -> toggleModule(
                                            ctx.getSource()::sendFeedback,
                                            StringArgumentType.getString(ctx, "module")
                                    ))))
            );
        });

        PulseOptMod.LOGGER.info("PulseOpt 0.1.0-alpha initialized (148 unique mixins). Press F9 or use ModMenu.");
    }

    private static int startBench(Consumer<Component> out, int seconds) {
        AdaptiveFpsGovernor.startBenchmark(seconds);
        out.accept(Component.literal("[PulseOpt] Запущен FPS бенчмарк на " + seconds + " сек (пресет: "
                        + PulseOptConfig.get().presetName + ")...")
                .withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int applyPreset(Consumer<Component> out, String preset) {
        PulseOptConfig cfg = PulseOptConfig.get();
        cfg.applyPreset(preset);
        PulseOptConfig.save();
        out.accept(Component.literal("[PulseOpt] Применён пресет: " + cfg.presetName)
                .withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int toggleModule(Consumer<Component> out, String module) {
        PulseOptConfig cfg = PulseOptConfig.get();
        boolean newState;
        switch (module.toLowerCase()) {
            case "all" -> {
                newState = cfg.enabled = !cfg.enabled;
                PulseOptConfig.FAST_ENABLED = newState;
                FrameThresholds.update(cfg, AdaptiveFpsGovernor.getScale());
                if (!newState) AdaptiveFpsGovernor.restoreVanillaSettings(Minecraft.getInstance());
            }
            case "glpipe" -> newState = cfg.fastGlPipeline = !cfg.fastGlPipeline;
            case "chunkcache" -> newState = cfg.fastChunkLookupCache = !cfg.fastChunkLookupCache;
            case "outlinepass" -> newState = cfg.skipEmptyEntityOutlinePass = !cfg.skipEmptyEntityOutlinePass;
            case "featurepipe" -> newState = cfg.fastFeaturePipeline = !cfg.fastFeaturePipeline;
            case "guipipe" -> newState = cfg.fastGuiPipeline = !cfg.fastGuiPipeline;
            case "pickcache" -> newState = cfg.stationaryPickCache = !cfg.stationaryPickCache;
            case "temporalent" -> newState = cfg.temporalEntityCache = !cfg.temporalEntityCache;
            case "temporalbe" -> newState = cfg.temporalBlockEntityCache = !cfg.temporalBlockEntityCache;
            case "fogubo" -> newState = cfg.fogUboDeltaCache = !cfg.fogUboDeltaCache;
            case "partquad" -> newState = cfg.fastParticleBillboards = !cfg.fastParticleBillboards;
            case "modelpart" -> newState = cfg.fastModelPartTransform = !cfg.fastModelPartTransform;
            case "fontwidth" -> newState = cfg.stringWidthCache = !cfg.stringWidthCache;
            case "textcache" -> newState = cfg.preparedTextCache = !cfg.preparedTextCache;
            case "scoreboard" -> newState = cfg.scoreboardLayoutCache = !cfg.scoreboardLayoutCache;
            case "equipextract" -> newState = cfg.fastDistantEquipmentExtract = !cfg.fastDistantEquipmentExtract;
            case "attrlookup" -> newState = cfg.fastAttributeLookup = !cfg.fastAttributeLookup;
            case "enchant" -> newState = cfg.fastEnchantmentLookup = !cfg.fastEnchantmentLookup;
            case "guiitems" -> newState = cfg.guiItemStateCache = !cfg.guiItemStateCache;
            case "fastchest" -> newState = cfg.fastChestExtract = !cfg.fastChestExtract;
            case "wallcull" -> newState = cfg.wallOcclusionCulling = !cfg.wallOcclusionCulling;
            case "camfluid" -> newState = cfg.cameraFluidCache = !cfg.cameraFluidCache;
            case "weathercache" -> newState = cfg.weatherColumnCache = !cfg.weatherColumnCache;
            case "braintick" -> newState = cfg.fastBrainTick = !cfg.fastBrainTick;
            case "voxelbounds" -> newState = cfg.voxelBoundsCache = !cfg.voxelBoundsCache;
            case "outlinecache" -> newState = cfg.blockOutlineCache = !cfg.blockOutlineCache;
            case "lightbudget" -> newState = cfg.smoothLightUpdateBudget = !cfg.smoothLightUpdateBudget;
            case "fastmath" -> newState = cfg.fastMathLut = !cfg.fastMathLut;
            case "goalselector" -> newState = cfg.fastGoalSelector = !cfg.fastGoalSelector;
            case "translucentsort" -> newState = cfg.smartTranslucentSort = !cfg.smartTranslucentSort;
            case "unfocusedcap" -> newState = cfg.unfocusedFpsCap = !cfg.unfocusedFpsCap;
            case "vignette" -> newState = cfg.skipVignette = !cfg.skipVignette;
            case "sensing" -> newState = cfg.serverSensingCache = !cfg.serverSensingCache;
            case "lightmap" -> newState = cfg.lightmapDeltaCache = !cfg.lightmapDeltaCache;
            case "envcache" -> newState = cfg.envAttributeFrameCache = !cfg.envAttributeFrameCache;
            case "shadowcache" -> newState = cfg.entityShadowCache = !cfg.entityShadowCache;
            case "audiopoll" -> newState = cfg.soundDevicePollThrottle = !cfg.soundDevicePollThrottle;
            case "speedalloc" -> newState = cfg.fastStationaryComputeSpeed = !cfg.fastStationaryComputeSpeed;
            case "biome" -> newState = cfg.biomeLookupCache = !cfg.biomeLookupCache;
            case "entlight" -> newState = cfg.entityLightCache = !cfg.entityLightCache;
            case "belight" -> newState = cfg.blockEntityLightCache = !cfg.blockEntityLightCache;
            case "partlight" -> newState = cfg.particleLightCache = !cfg.particleLightCache;
            case "emptyarmorstands" -> newState = cfg.cullEmptyInvisibleArmorStands = !cfg.cullEmptyInvisibleArmorStands;
            case "equiptick" -> newState = cfg.skipClientRemoteEquipmentTick = !cfg.skipClientRemoteEquipmentTick;
            case "wallcheck" -> newState = cfg.skipClientRemoteWallCheck = !cfg.skipClientRemoteWallCheck;
            case "toastmusic" -> newState = cfg.skipIdleToastMusicTicks = !cfg.skipIdleToastMusicTicks;
            case "layerloop" -> newState = cfg.fastLayerLoopShortCircuit = !cfg.fastLayerLoopShortCircuit;
            case "partphys" -> newState = cfg.skipDistantParticlePhysics = !cfg.skipDistantParticlePhysics;
            case "armorglint" -> newState = cfg.cullDistantArmorGlintTrim = !cfg.cullDistantArmorGlintTrim;
            case "playerskin" -> newState = cfg.cullDistantPlayerSecondLayer = !cfg.cullDistantPlayerSecondLayer;
            case "textdisplays" -> newState = cfg.cullDistantTextDisplays = !cfg.cullDistantTextDisplays;
            case "lecterns" -> newState = cfg.cullDistantLecternBooks = !cfg.cullDistantLecternBooks;
            case "bellconduit" -> newState = cfg.cullDistantBellConduits = !cfg.cullDistantBellConduits;
            case "shelfvault" -> newState = cfg.cullDistantShelfVaultItems = !cfg.cullDistantShelfVaultItems;
            case "viewcone" -> newState = cfg.viewConeFrustumPreCull = !cfg.viewConeFrustumPreCull;
            case "remotepush" -> newState = cfg.skipClientRemotePush = !cfg.skipClientRemotePush;
            case "blockeffects" -> newState = cfg.skipClientRemoteBlockEffects = !cfg.skipClientRemoteBlockEffects;
            case "fluids" -> newState = cfg.skipClientRemoteFluids = !cfg.skipClientRemoteFluids;
            case "beticks" -> newState = cfg.throttleClientBlockEntityTicks = !cfg.throttleClientBlockEntityTicks;
            case "ambientscan" -> newState = cfg.fastAmbientBlockScan = !cfg.fastAmbientBlockScan;
            case "walkanim" -> newState = cfg.cullOffScreenWalkAnim = !cfg.cullOffScreenWalkAnim;
            case "ambientsounds" -> newState = cfg.throttleAmbientSounds = !cfg.throttleAmbientSounds;
            case "tutorial" -> newState = cfg.skipIdleTutorialTicks = !cfg.skipIdleTutorialTicks;
            case "potions" -> newState = cfg.cullOffScreenPotionEffects = !cfg.cullOffScreenPotionEffects;
            case "sprint" -> newState = cfg.cullOffScreenSprintParticles = !cfg.cullOffScreenSprintParticles;
            case "staticdecor" -> newState = cfg.staticDecorationTickSkip = !cfg.staticDecorationTickSkip;
            case "itemticks" -> newState = cfg.stationaryItemTickSkip = !cfg.stationaryItemTickSkip;
            case "texupload" -> newState = cfg.textureAtlasUploadThrottle = !cfg.textureAtlasUploadThrottle;
            case "items" -> newState = cfg.simplifyDroppedItems = !cfg.simplifyDroppedItems;
            case "itemframeitems" -> newState = cfg.cullDistantItemFrameItems = !cfg.cullDistantItemFrameItems;
            case "banners" -> newState = cfg.cullDistantBannerPatterns = !cfg.cullDistantBannerPatterns;
            case "campfires" -> newState = cfg.cullDistantCampfireItems = !cfg.cullDistantCampfireItems;
            case "splash" -> newState = cfg.offScreenWaterSplashCull = !cfg.offScreenWaterSplashCull;
            case "blockbreak" -> newState = cfg.offScreenBlockBreakCull = !cfg.offScreenBlockBreakCull;
            case "priority" -> newState = cfg.boostRenderThreadPriority = !cfg.boostRenderThreadPriority;
            case "turbo" -> {
                newState = cfg.adaptiveFpsGovernor = !cfg.adaptiveFpsGovernor;
                if (!newState) AdaptiveFpsGovernor.reset();
            }
            case "autord" -> {
                newState = cfg.dynamicChunkDistance = !cfg.dynamicChunkDistance;
                if (!newState) AdaptiveFpsGovernor.restoreVanillaRenderDistance(Minecraft.getInstance());
            }
            case "hud" -> newState = cfg.showFpsHud = !cfg.showFpsHud;
            case "graph" -> newState = cfg.showHudGraph = !cfg.showHudGraph;
            case "telemetry" -> newState = cfg.collectTelemetry = !cfg.collectTelemetry;
            case "entities" -> newState = cfg.entityRenderCulling = !cfg.entityRenderCulling;
            case "layers" -> newState = cfg.distantLayerCulling = !cfg.distantLayerCulling;
            case "extralayers" -> newState = cfg.cullExtraLayers = !cfg.cullExtraLayers;
            case "blockentities" -> newState = cfg.blockEntityRenderCulling = !cfg.blockEntityRenderCulling;
            case "spawners" -> newState = cfg.cullSpawnerMobs = !cfg.cullSpawnerMobs;
            case "beacons" -> newState = cfg.cullDistantBeacons = !cfg.cullDistantBeacons;
            case "enchantbooks" -> newState = cfg.cullEnchantBooks = !cfg.cullEnchantBooks;
            case "signtext" -> newState = cfg.signTextCulling = !cfg.signTextCulling;
            case "fire" -> newState = cfg.cullDistantFire = !cfg.cullDistantFire;
            case "shadows" -> newState = cfg.shadowCulling = !cfg.shadowCulling;
            case "nametags" -> newState = cfg.nametagCulling = !cfg.nametagCulling;
            case "glint" -> newState = cfg.disableEnchantmentGlint = !cfg.disableEnchantmentGlint;
            case "clouds" -> newState = cfg.skipClouds = !cfg.skipClouds;
            case "sky" -> newState = cfg.fastSky = !cfg.fastSky;
            case "weather" -> newState = cfg.fastWeather = !cfg.fastWeather;
            case "border" -> newState = cfg.cullWorldBorder = !cfg.cullWorldBorder;
            case "clientticks" -> newState = cfg.clientEntityTickThrottling = !cfg.clientEntityTickThrottling;
            case "ambientparticles" -> newState = cfg.cullAmbientParticles = !cfg.cullAmbientParticles;
            case "particles" -> newState = cfg.particleBudget = !cfg.particleBudget;
            case "sound" -> newState = cfg.soundOptimization = !cfg.soundOptimization;
            case "animate" -> newState = cfg.animateTickThrottling = !cfg.animateTickThrottling;
            case "mobai" -> newState = cfg.distantMobAiThrottling = !cfg.distantMobAiThrottling;
            case "mobdespawn" -> newState = cfg.serverMobDespawnThrottle = !cfg.serverMobDespawnThrottle;
            case "villager" -> newState = cfg.idleVillagerThrottling = !cfg.idleVillagerThrottling;
            case "xp" -> newState = cfg.xpOrbFastMerge = !cfg.xpOrbFastMerge;
            default -> {
                out.accept(Component.literal("[PulseOpt] Неизвестный модуль: " + module)
                        .withStyle(ChatFormatting.RED));
                return 0;
            }
        }
        if (!module.equalsIgnoreCase("hud") && !module.equalsIgnoreCase("graph")
                && !module.equalsIgnoreCase("turbo") && !module.equalsIgnoreCase("telemetry")) {
            cfg.presetName = "CUSTOM";
        }
        PulseOptConfig.save();
        out.accept(Component.literal("[PulseOpt] Модуль '" + module + "': " + (newState ? "ВКЛ" : "ВЫКЛ"))
                .withStyle(newState ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return 1;
    }

    private static void sendStatus(Consumer<Component> out) {
        PulseOptConfig cfg = PulseOptConfig.get();
        List<String> companions = PulseOptMixinPlugin.getDetectedCompanions();
        out.accept(Component.literal("=== PulseOpt 0.1.0-alpha (MC 26.2, 148 unique mixins) ===").withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("Пресет: " + cfg.presetName
                + " | Тема: " + cfg.uiTheme
                + " | Стаб.: " + AdaptiveFpsGovernor.getStabilityScore() + "%"
                + " | LightCache: " + LightCache.getHitRatePercent() + "%"
                + " | 1%: " + AdaptiveFpsGovernor.getOnePercentLowFps()
                + " | " + AdaptiveFpsGovernor.getSavedOpsPerSec() + " оп/с")
                .withStyle(ChatFormatting.GRAY));
        out.accept(Component.literal(AdaptiveFpsGovernor.diagnoseBottleneck()).withStyle(ChatFormatting.GREEN));
        out.accept(Component.literal("Меню: [F9] | A/B Тест: /pulseopt compare | Бенчмарк: /pulseopt bench | Компаньонов: " + companions.size())
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void sendStats(Consumer<Component> out) {
        out.accept(Component.literal("=== PulseOpt 0.1.0-alpha — Сэкономлено ===").withStyle(ChatFormatting.GOLD));
        if (!PulseOptStats.TRACKING) {
            out.accept(Component.literal("Фоновая телеметрия выключена (0% нагрузки в игре). Вкл: /pulseopt toggle telemetry или откройте [F9].")
                    .withStyle(ChatFormatting.YELLOW));
        }
        out.accept(Component.literal("• GL-Dedup / PassMerge / RTPrep / ChunkL1 / GPU-Pass: "
                + PulseOptStats.GL_CALLS_SAVED.get() + " / "
                + PulseOptStats.RENDER_PASSES_MERGED.get() + " / "
                + PulseOptStats.RENDER_TYPE_PREP_SAVED.get() + " / "
                + PulseOptStats.CHUNK_LOOKUPS_CACHED.get() + " / "
                + PulseOptStats.GPU_PASSES_SKIPPED.get()).withStyle(ChatFormatting.GOLD));
        out.accept(Component.literal("• GUI-Pipe / FeatVert / Pick / TempEnt+BE / GUI-Items: "
                + PulseOptStats.GUI_PIPELINE_SAVED.get() + " / "
                + PulseOptStats.FEATURE_VERTS_FAST.get() + " / "
                + PulseOptStats.PICK_RAYCASTS_CACHED.get() + " / "
                + (PulseOptStats.TEMPORAL_ENTITIES_CACHED.get() + PulseOptStats.TEMPORAL_BE_CACHED.get()) + " / "
                + PulseOptStats.GUI_ITEMS_CACHED.get()).withStyle(ChatFormatting.GOLD));
        out.accept(Component.literal("• Chests / WallOcc / Syscalls / Vec3 / Scoreboard: "
                + PulseOptStats.CHESTS_FAST_EXTRACTED.get() + " / "
                + PulseOptStats.WALL_OCCLUDED.get() + " / "
                + PulseOptStats.SYSCALLS_SAVED.get() + " / "
                + PulseOptStats.VEC3_ALLOCS_SAVED.get() + " / "
                + PulseOptStats.SCOREBOARD_CACHED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• EquipExt / BEExt / Attr / Brain / PrepText: "
                + PulseOptStats.EQUIPMENT_EXTRACTS_SKIPPED.get() + " / "
                + PulseOptStats.BE_EXTRACTS_SKIPPED.get() + " / "
                + PulseOptStats.ATTR_ALLOCS_SAVED.get() + " / "
                + PulseOptStats.BRAIN_ALLOCS_SAVED.get() + " / "
                + PulseOptStats.PREPARED_TEXT_CACHED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• VoxelBounds / Outline / LightBudget / Goals / Fog UBO: "
                + PulseOptStats.VOXEL_BOUNDS_CACHED.get() + " / "
                + PulseOptStats.OUTLINE_CACHE_HITS.get() + " / "
                + PulseOptStats.LIGHT_UPDATES_PACED.get() + " / "
                + PulseOptStats.GOAL_ALLOCS_SAVED.get() + " / "
                + PulseOptStats.FOG_UBOS_SKIPPED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• ModelPart / PartQuads / FontWidth / TranslSort / Lightmap: "
                + (PulseOptStats.MODEL_MATRICES_FAST.get() + PulseOptStats.MODEL_CUBES_FAST.get()) + " / "
                + PulseOptStats.PARTICLE_QUADS_FAST.get() + " / "
                + PulseOptStats.STRING_WIDTHS_CACHED.get() + " / "
                + PulseOptStats.TRANSLUCENT_SORTS_SKIPPED.get() + " / "
                + PulseOptStats.LIGHTMAP_PASSES_SKIPPED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• Env / Shadows / OpenAL / SpeedVec3 / Свет (Hit " + LightCache.getHitRatePercent() + "%) / Биомы: "
                + PulseOptStats.ENV_ATTRS_CACHED.get() + " / "
                + PulseOptStats.SHADOWS_CACHED.get() + " / "
                + PulseOptStats.AUDIO_POLLS_SKIPPED.get() + " / "
                + PulseOptStats.SPEED_ALLOCS_SAVED.get() + " / "
                + PulseOptStats.totalLightCacheHits() + " / "
                + PulseOptStats.BIOMES_CACHED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• Слои-цикл / Toast+Music / isInWall / EquipTick / PartPhys: "
                + PulseOptStats.LAYER_LOOPS_SKIPPED.get() + " / "
                + PulseOptStats.IDLE_UI_MUSIC_SKIPPED.get() + " / "
                + PulseOptStats.WALL_CHECKS_SKIPPED.get() + " / "
                + PulseOptStats.EQUIPMENT_TICKS_SKIPPED.get() + " / "
                + PulseOptStats.PARTICLE_PHYSICS_SKIPPED.get()).withStyle(ChatFormatting.AQUA));
        out.accept(Component.literal("• View-Cone / Push / BlockFx / Fluid: "
                + PulseOptStats.VIEW_CONE_CULLED.get() + " / "
                + PulseOptStats.PUSH_QUERIES_SKIPPED.get() + " / "
                + PulseOptStats.BLOCK_EFFECTS_SKIPPED.get() + " / "
                + PulseOptStats.FLUID_SCANS_SKIPPED.get()).withStyle(ChatFormatting.GREEN));
        out.accept(Component.literal("• BE-тики / Ambient / Walk / GPU Tex: "
                + PulseOptStats.BLOCK_ENTITY_TICKS_SKIPPED.get() + " / "
                + PulseOptStats.AMBIENT_SCANS_SKIPPED.get() + " / "
                + PulseOptStats.WALK_ANIM_SKIPPED.get() + " / "
                + PulseOptStats.TEXTURE_UPLOADS_SKIPPED.get()).withStyle(ChatFormatting.GREEN));
        out.accept(Component.literal("• Рамки / Знам+Кост / Каф+Кол+Конд / TextDisp / 11-сл.: "
                + PulseOptStats.ITEM_FRAME_LOD_SAVED.get() + " / "
                + PulseOptStats.BANNER_CAMPFIRE_SAVED.get() + " / "
                + PulseOptStats.MICRO_BE_LOD_SAVED.get() + " / "
                + PulseOptStats.TEXT_DISPLAY_CULLED.get() + " / "
                + PulseOptStats.LAYERS_CULLED.get()).withStyle(ChatFormatting.WHITE));
        out.accept(Component.literal("Всего сэкономлено движком: " + PulseOptStats.totalSaved()
                + " (" + AdaptiveFpsGovernor.getSavedOpsPerSec() + " оп/с)").withStyle(ChatFormatting.GOLD));
    }
}
