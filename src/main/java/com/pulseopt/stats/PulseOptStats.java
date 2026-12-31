package com.pulseopt.stats;

import java.util.concurrent.atomic.LongAdder;

/**
 * PulseOpt 0.3.0-alpha Zero-Overhead On-Demand Telemetry Engine:
 * - TRACKING is FALSE by default during normal gameplay (1 predicted static branch -> 0 writes,
 *   0 L1d cache-line dirtying across all 86 counters, 0 LongAdder CAS/probe calls!).
 * - Automatically activates ONLY while the F9 menu is open (UI_OPEN) or when collectTelemetry is enabled.
 */
public final class PulseOptStats {
    public static volatile boolean TRACKING = false;
    public static volatile boolean UI_OPEN = false;
    public static volatile boolean CONFIG_TELEMETRY = false;

    public static void syncTracking(boolean modEnabled, boolean configTelemetry) {
        CONFIG_TELEMETRY = configTelemetry;
        TRACKING = modEnabled && (configTelemetry || UI_OPEN);
    }

    public static void setUiOpen(boolean open) {
        UI_OPEN = open;
        TRACKING = com.pulseopt.config.PulseOptConfig.FAST_ENABLED && (CONFIG_TELEMETRY || open);
    }

    public static final class RenderCounter {
        @SuppressWarnings("unused")
        private long p1, p2, p3, p4, p5, p6, p7;
        private long value;
        @SuppressWarnings("unused")
        private long q1, q2, q3, q4, q5, q6, q7;

        public long incrementAndGet() {
            if (!TRACKING) {
                return this.value;
            }
            return ++this.value;
        }

        public void inc() {
            if (TRACKING) {
                this.value++;
            }
        }

        public long get() {
            return this.value;
        }

        public void set(long v) {
            this.value = v;
        }
    }

    public static final class ConcurrentCounter {
        private final LongAdder adder = new LongAdder();

        public long incrementAndGet() {
            if (TRACKING) {
                this.adder.increment();
            }
            return 0L;
        }

        public void inc() {
            if (TRACKING) {
                this.adder.increment();
            }
        }

        public void add(long delta) {
            if (TRACKING) {
                this.adder.add(delta);
            }
        }

        public long get() {
            return this.adder.sum();
        }

        public void set(long v) {
            this.adder.reset();
            if (v != 0L) {
                this.adder.add(v);
            }
        }
    }

    // Zero-Alloc Light, Shadow, Fog, Font, Scoreboard & Biome Caches
    public static final RenderCounter ENTITY_LIGHTS_CACHED = new RenderCounter();
    public static final RenderCounter BE_LIGHTS_CACHED = new RenderCounter();
    public static final ConcurrentCounter PARTICLE_LIGHTS_CACHED = new ConcurrentCounter();
    public static final ConcurrentCounter BIOMES_CACHED = new ConcurrentCounter();
    public static final RenderCounter LIGHTMAP_PASSES_SKIPPED = new RenderCounter();
    public static final RenderCounter FOG_UBOS_SKIPPED = new RenderCounter();
    public static final ConcurrentCounter ENV_ATTRS_CACHED = new ConcurrentCounter();
    public static final RenderCounter SHADOWS_CACHED = new RenderCounter();
    public static final RenderCounter STRING_WIDTHS_CACHED = new RenderCounter();
    public static final RenderCounter PREPARED_TEXT_CACHED = new RenderCounter();
    public static final RenderCounter SCOREBOARD_CACHED = new RenderCounter();
    public static final RenderCounter OUTLINE_CACHE_HITS = new RenderCounter();
    public static final RenderCounter LIGHT_UPDATES_PACED = new RenderCounter();
    public static final ConcurrentCounter VOXEL_BOUNDS_CACHED = new ConcurrentCounter();
    public static final ConcurrentCounter GOAL_ALLOCS_SAVED = new ConcurrentCounter();
    public static final ConcurrentCounter ATTR_ALLOCS_SAVED = new ConcurrentCounter();
    public static final ConcurrentCounter BRAIN_ALLOCS_SAVED = new ConcurrentCounter();
    public static final RenderCounter AUDIO_POLLS_SKIPPED = new RenderCounter();
    public static final ConcurrentCounter SPEED_ALLOCS_SAVED = new ConcurrentCounter();

    // Zero-Alloc 0.2.0-alpha Geometry, Extraction & Chunk Sort Fast Paths
    public static final RenderCounter PARTICLE_QUADS_FAST = new RenderCounter();
    public static final RenderCounter MODEL_MATRICES_FAST = new RenderCounter();
    public static final RenderCounter MODEL_CUBES_FAST = new RenderCounter();
    public static final RenderCounter TRANSLUCENT_SORTS_SKIPPED = new RenderCounter();
    public static final RenderCounter PARTICLE_EXTRACTS_CULLED = new RenderCounter();
    public static final RenderCounter EQUIPMENT_EXTRACTS_SKIPPED = new RenderCounter();
    public static final RenderCounter BE_EXTRACTS_SKIPPED = new RenderCounter();
    public static final RenderCounter GUI_ITEMS_CACHED = new RenderCounter();
    public static final RenderCounter CHESTS_FAST_EXTRACTED = new RenderCounter();
    public static final RenderCounter WALL_OCCLUDED = new RenderCounter();
    public static final RenderCounter SYSCALLS_SAVED = new RenderCounter();
    public static final ConcurrentCounter VEC3_ALLOCS_SAVED = new ConcurrentCounter();
    public static final RenderCounter GPU_PASSES_SKIPPED = new RenderCounter();
    public static final RenderCounter GUI_PIPELINE_SAVED = new RenderCounter();
    public static final RenderCounter FEATURE_VERTS_FAST = new RenderCounter();
    public static final RenderCounter PICK_RAYCASTS_CACHED = new RenderCounter();
    public static final RenderCounter TEMPORAL_ENTITIES_CACHED = new RenderCounter();
    public static final RenderCounter TEMPORAL_BE_CACHED = new RenderCounter();
    public static final RenderCounter RENDER_TYPE_PREP_SAVED = new RenderCounter();
    public static final RenderCounter CHUNK_LOOKUPS_CACHED = new RenderCounter();
    public static final RenderCounter GL_CALLS_SAVED = new RenderCounter();
    public static final RenderCounter RENDER_PASSES_MERGED = new RenderCounter();

    // Pure Engine CPU/GPU Pipeline Savings
    public static final RenderCounter VIEW_CONE_CULLED = new RenderCounter();
    public static final RenderCounter EMPTY_ARMORSTANDS_CULLED = new RenderCounter();
    public static final RenderCounter EQUIPMENT_TICKS_SKIPPED = new RenderCounter();
    public static final RenderCounter WALL_CHECKS_SKIPPED = new RenderCounter();
    public static final ConcurrentCounter PARTICLE_PHYSICS_SKIPPED = new ConcurrentCounter();
    public static final RenderCounter ARMOR_GLINT_TRIM_SAVED = new RenderCounter();
    public static final RenderCounter PLAYER_SKIN_LOD_SAVED = new RenderCounter();
    public static final RenderCounter LAYER_LOOPS_SKIPPED = new RenderCounter();
    public static final RenderCounter IDLE_UI_MUSIC_SKIPPED = new RenderCounter();
    public static final ConcurrentCounter PUSH_QUERIES_SKIPPED = new ConcurrentCounter();
    public static final RenderCounter BLOCK_EFFECTS_SKIPPED = new RenderCounter();
    public static final RenderCounter FLUID_SCANS_SKIPPED = new RenderCounter();
    public static final RenderCounter BLOCK_ENTITY_TICKS_SKIPPED = new RenderCounter();
    public static final RenderCounter AMBIENT_SCANS_SKIPPED = new RenderCounter();
    public static final RenderCounter WALK_ANIM_SKIPPED = new RenderCounter();
    public static final RenderCounter AMBIENT_TUTORIAL_SKIPPED = new RenderCounter();
    public static final RenderCounter POTION_SPRINT_CULLED = new RenderCounter();
    public static final RenderCounter STATIC_DECOR_TICKS_SKIPPED = new RenderCounter();
    public static final RenderCounter TEXTURE_UPLOADS_SKIPPED = new RenderCounter();
    public static final RenderCounter BREAK_SPLASH_CULLED = new RenderCounter();

    // Direct GPU / Draw-call savings
    public static final RenderCounter ENTITIES_CULLED = new RenderCounter();
    public static final RenderCounter ITEM_CLUSTERS_SIMPLIFIED = new RenderCounter();
    public static final RenderCounter ITEM_FRAME_LOD_SAVED = new RenderCounter();
    public static final RenderCounter BANNER_CAMPFIRE_SAVED = new RenderCounter();
    public static final RenderCounter MICRO_BE_LOD_SAVED = new RenderCounter();
    public static final RenderCounter TEXT_DISPLAY_CULLED = new RenderCounter();
    public static final RenderCounter LAYERS_CULLED = new RenderCounter();
    public static final RenderCounter BLOCK_ENTITIES_CULLED = new RenderCounter();
    public static final RenderCounter SPAWNER_MOBS_CULLED = new RenderCounter();
    public static final RenderCounter BEACON_ENCHANT_CULLED = new RenderCounter();
    public static final RenderCounter SIGN_TEXT_CULLED = new RenderCounter();
    public static final RenderCounter FIRE_OVERLAYS_CULLED = new RenderCounter();
    public static final RenderCounter SHADOWS_CULLED = new RenderCounter();
    public static final RenderCounter NAMETAGS_CULLED = new RenderCounter();
    public static final RenderCounter GLINTS_CULLED = new RenderCounter();
    public static final RenderCounter SKY_CLOUD_WEATHER_SKIPPED = new RenderCounter();

    // Client CPU tick & audio/particle savings
    public static final RenderCounter CLIENT_ENTITY_TICKS_SKIPPED = new RenderCounter();
    public static final ConcurrentCounter SOUNDS_CULLED = new ConcurrentCounter();
    public static final ConcurrentCounter PARTICLES_CULLED = new ConcurrentCounter();
    public static final RenderCounter ANIMATE_TICKS_SKIPPED = new RenderCounter();

    // Server / Integrated Server TPS savings
    public static final ConcurrentCounter MOB_AI_TICKS_SKIPPED = new ConcurrentCounter();
    public static final ConcurrentCounter MOB_DESPAWN_SKIPPED = new ConcurrentCounter();
    public static final ConcurrentCounter SENSING_LOS_CACHED = new ConcurrentCounter();
    public static final ConcurrentCounter VILLAGER_TICKS_SKIPPED = new ConcurrentCounter();
    public static final ConcurrentCounter SERVER_ITEM_MERGES_SKIPPED = new ConcurrentCounter();
    public static final ConcurrentCounter XP_ORBS_MERGED = new ConcurrentCounter();

    // Diagnostics
    public static final RenderCounter STUTTER_SPIKES = new RenderCounter();

    private PulseOptStats() {
    }

    public static void reset() {
        ENTITY_LIGHTS_CACHED.set(0);
        BE_LIGHTS_CACHED.set(0);
        PARTICLE_LIGHTS_CACHED.set(0);
        BIOMES_CACHED.set(0);
        LIGHTMAP_PASSES_SKIPPED.set(0);
        FOG_UBOS_SKIPPED.set(0);
        ENV_ATTRS_CACHED.set(0);
        SHADOWS_CACHED.set(0);
        STRING_WIDTHS_CACHED.set(0);
        PREPARED_TEXT_CACHED.set(0);
        SCOREBOARD_CACHED.set(0);
        OUTLINE_CACHE_HITS.set(0);
        LIGHT_UPDATES_PACED.set(0);
        VOXEL_BOUNDS_CACHED.set(0);
        GOAL_ALLOCS_SAVED.set(0);
        ATTR_ALLOCS_SAVED.set(0);
        BRAIN_ALLOCS_SAVED.set(0);
        AUDIO_POLLS_SKIPPED.set(0);
        SPEED_ALLOCS_SAVED.set(0);
        PARTICLE_QUADS_FAST.set(0);
        MODEL_MATRICES_FAST.set(0);
        MODEL_CUBES_FAST.set(0);
        TRANSLUCENT_SORTS_SKIPPED.set(0);
        PARTICLE_EXTRACTS_CULLED.set(0);
        EQUIPMENT_EXTRACTS_SKIPPED.set(0);
        BE_EXTRACTS_SKIPPED.set(0);
        GUI_ITEMS_CACHED.set(0);
        CHESTS_FAST_EXTRACTED.set(0);
        WALL_OCCLUDED.set(0);
        SYSCALLS_SAVED.set(0);
        VEC3_ALLOCS_SAVED.set(0);
        GPU_PASSES_SKIPPED.set(0);
        GUI_PIPELINE_SAVED.set(0);
        FEATURE_VERTS_FAST.set(0);
        PICK_RAYCASTS_CACHED.set(0);
        TEMPORAL_ENTITIES_CACHED.set(0);
        TEMPORAL_BE_CACHED.set(0);
        RENDER_TYPE_PREP_SAVED.set(0);
        CHUNK_LOOKUPS_CACHED.set(0);
        GL_CALLS_SAVED.set(0);
        RENDER_PASSES_MERGED.set(0);
        VIEW_CONE_CULLED.set(0);
        EMPTY_ARMORSTANDS_CULLED.set(0);
        EQUIPMENT_TICKS_SKIPPED.set(0);
        WALL_CHECKS_SKIPPED.set(0);
        PARTICLE_PHYSICS_SKIPPED.set(0);
        ARMOR_GLINT_TRIM_SAVED.set(0);
        PLAYER_SKIN_LOD_SAVED.set(0);
        LAYER_LOOPS_SKIPPED.set(0);
        IDLE_UI_MUSIC_SKIPPED.set(0);
        PUSH_QUERIES_SKIPPED.set(0);
        BLOCK_EFFECTS_SKIPPED.set(0);
        FLUID_SCANS_SKIPPED.set(0);
        BLOCK_ENTITY_TICKS_SKIPPED.set(0);
        AMBIENT_SCANS_SKIPPED.set(0);
        WALK_ANIM_SKIPPED.set(0);
        AMBIENT_TUTORIAL_SKIPPED.set(0);
        POTION_SPRINT_CULLED.set(0);
        STATIC_DECOR_TICKS_SKIPPED.set(0);
        TEXTURE_UPLOADS_SKIPPED.set(0);
        BREAK_SPLASH_CULLED.set(0);
        ENTITIES_CULLED.set(0);
        ITEM_CLUSTERS_SIMPLIFIED.set(0);
        ITEM_FRAME_LOD_SAVED.set(0);
        BANNER_CAMPFIRE_SAVED.set(0);
        MICRO_BE_LOD_SAVED.set(0);
        TEXT_DISPLAY_CULLED.set(0);
        LAYERS_CULLED.set(0);
        BLOCK_ENTITIES_CULLED.set(0);
        SPAWNER_MOBS_CULLED.set(0);
        BEACON_ENCHANT_CULLED.set(0);
        SIGN_TEXT_CULLED.set(0);
        FIRE_OVERLAYS_CULLED.set(0);
        SHADOWS_CULLED.set(0);
        NAMETAGS_CULLED.set(0);
        GLINTS_CULLED.set(0);
        SKY_CLOUD_WEATHER_SKIPPED.set(0);
        CLIENT_ENTITY_TICKS_SKIPPED.set(0);
        SOUNDS_CULLED.set(0);
        PARTICLES_CULLED.set(0);
        ANIMATE_TICKS_SKIPPED.set(0);
        MOB_AI_TICKS_SKIPPED.set(0);
        MOB_DESPAWN_SKIPPED.set(0);
        SENSING_LOS_CACHED.set(0);
        VILLAGER_TICKS_SKIPPED.set(0);
        SERVER_ITEM_MERGES_SKIPPED.set(0);
        XP_ORBS_MERGED.set(0);
        STUTTER_SPIKES.set(0);
    }

    public static long totalLightCacheHits() {
        return ENTITY_LIGHTS_CACHED.get() + BE_LIGHTS_CACHED.get() + PARTICLE_LIGHTS_CACHED.get();
    }

    public static long totalRenderSaved() {
        return totalLightCacheHits()
                + LIGHTMAP_PASSES_SKIPPED.get()
                + FOG_UBOS_SKIPPED.get()
                + SHADOWS_CACHED.get()
                + STRING_WIDTHS_CACHED.get()
                + PREPARED_TEXT_CACHED.get()
                + SCOREBOARD_CACHED.get()
                + OUTLINE_CACHE_HITS.get()
                + LIGHT_UPDATES_PACED.get()
                + PARTICLE_QUADS_FAST.get()
                + MODEL_MATRICES_FAST.get()
                + MODEL_CUBES_FAST.get()
                + TRANSLUCENT_SORTS_SKIPPED.get()
                + PARTICLE_EXTRACTS_CULLED.get()
                + EQUIPMENT_EXTRACTS_SKIPPED.get()
                + BE_EXTRACTS_SKIPPED.get()
                + GUI_ITEMS_CACHED.get()
                + CHESTS_FAST_EXTRACTED.get()
                + WALL_OCCLUDED.get()
                + SYSCALLS_SAVED.get()
                + GPU_PASSES_SKIPPED.get()
                + GUI_PIPELINE_SAVED.get()
                + FEATURE_VERTS_FAST.get()
                + PICK_RAYCASTS_CACHED.get()
                + TEMPORAL_ENTITIES_CACHED.get()
                + TEMPORAL_BE_CACHED.get()
                + RENDER_TYPE_PREP_SAVED.get()
                + CHUNK_LOOKUPS_CACHED.get()
                + GL_CALLS_SAVED.get()
                + RENDER_PASSES_MERGED.get()
                + VIEW_CONE_CULLED.get()
                + EMPTY_ARMORSTANDS_CULLED.get()
                + ARMOR_GLINT_TRIM_SAVED.get()
                + PLAYER_SKIN_LOD_SAVED.get()
                + LAYER_LOOPS_SKIPPED.get()
                + ENTITIES_CULLED.get()
                + ITEM_CLUSTERS_SIMPLIFIED.get()
                + ITEM_FRAME_LOD_SAVED.get()
                + BANNER_CAMPFIRE_SAVED.get()
                + MICRO_BE_LOD_SAVED.get()
                + TEXT_DISPLAY_CULLED.get()
                + LAYERS_CULLED.get()
                + BLOCK_ENTITIES_CULLED.get()
                + SPAWNER_MOBS_CULLED.get()
                + BEACON_ENCHANT_CULLED.get()
                + SIGN_TEXT_CULLED.get()
                + FIRE_OVERLAYS_CULLED.get()
                + SHADOWS_CULLED.get()
                + NAMETAGS_CULLED.get()
                + GLINTS_CULLED.get()
                + SKY_CLOUD_WEATHER_SKIPPED.get()
                + TEXTURE_UPLOADS_SKIPPED.get();
    }

    public static long totalSaved() {
        return totalRenderSaved()
                + BIOMES_CACHED.get()
                + ENV_ATTRS_CACHED.get()
                + VOXEL_BOUNDS_CACHED.get()
                + GOAL_ALLOCS_SAVED.get()
                + ATTR_ALLOCS_SAVED.get()
                + BRAIN_ALLOCS_SAVED.get()
                + AUDIO_POLLS_SKIPPED.get()
                + SPEED_ALLOCS_SAVED.get()
                + VEC3_ALLOCS_SAVED.get()
                + EQUIPMENT_TICKS_SKIPPED.get()
                + WALL_CHECKS_SKIPPED.get()
                + PARTICLE_PHYSICS_SKIPPED.get()
                + IDLE_UI_MUSIC_SKIPPED.get()
                + PUSH_QUERIES_SKIPPED.get()
                + BLOCK_EFFECTS_SKIPPED.get()
                + FLUID_SCANS_SKIPPED.get()
                + BLOCK_ENTITY_TICKS_SKIPPED.get()
                + AMBIENT_SCANS_SKIPPED.get()
                + WALK_ANIM_SKIPPED.get()
                + AMBIENT_TUTORIAL_SKIPPED.get()
                + POTION_SPRINT_CULLED.get()
                + STATIC_DECOR_TICKS_SKIPPED.get()
                + BREAK_SPLASH_CULLED.get()
                + CLIENT_ENTITY_TICKS_SKIPPED.get()
                + SOUNDS_CULLED.get()
                + PARTICLES_CULLED.get()
                + ANIMATE_TICKS_SKIPPED.get()
                + MOB_AI_TICKS_SKIPPED.get()
                + MOB_DESPAWN_SKIPPED.get()
                + SENSING_LOS_CACHED.get()
                + VILLAGER_TICKS_SKIPPED.get()
                + SERVER_ITEM_MERGES_SKIPPED.get()
                + XP_ORBS_MERGED.get();
    }
}
