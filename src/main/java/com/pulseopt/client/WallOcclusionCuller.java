package com.pulseopt.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha Built-In Zero-Allocation 3D DDA Solid-Block Occlusion Culler:
 * - Traces 5 rays (center + 4 safety-padded outer AABB corners) directly through LevelChunkSection arrays
 *   with ZERO BlockPos / Vec3 heap allocations!
 * - Only occludes on solid opaque full-cube blocks (state.canOcclude() && state.isSolidRender()),
 *   so glass, leaves, slabs, fences, stairs, doors, and transparent blocks NEVER cause false culling!
 * - 1024-slot 2-way associative cache (100ms TTL, instant invalidation if camera or target moves > 0.35 blocks).
 * - Automatically deferred when EntityCulling mod is installed (zero double-work!).
 */
public final class WallOcclusionCuller {
    private static final int CAP = 1024;
    private static final int MASK = CAP - 1;
    private static final long TTL_MS = 100L;
    private static final double MOVE_TOL_SQ = 0.1225; // 0.35^2

    private static final long[] KEYS = new long[CAP];
    private static final long[] TIMES = new long[CAP];
    private static final float[] CAM_X = new float[CAP];
    private static final float[] CAM_Y = new float[CAP];
    private static final float[] CAM_Z = new float[CAP];
    private static final float[] TGT_X = new float[CAP];
    private static final float[] TGT_Y = new float[CAP];
    private static final float[] TGT_Z = new float[CAP];
    private static final byte[] RESULTS = new byte[CAP]; // 0 = empty, 1 = visible, 2 = occluded
    private static int generation = 1;
    private static final int[] GENS = new int[CAP];

    private WallOcclusionCuller() {
    }

    public static void clearNow() {
        generation++;
        Arrays.fill(GENS, 0);
        Arrays.fill(RESULTS, (byte) 0);
    }

    public static boolean isEntityOccluded(int entityId, AABB box, double camX, double camY, double camZ) {
        if (box == null) {
            return false;
        }
        long key = ((long) entityId << 1) | 1L;
        double cx = (box.minX + box.maxX) * 0.5;
        double cy = (box.minY + box.maxY) * 0.5;
        double cz = (box.minZ + box.maxZ) * 0.5;
        return checkCachedOrTrace(key, box.minX - 0.2, box.minY - 0.2, box.minZ - 0.2,
                box.maxX + 0.2, box.maxY + 0.2, box.maxZ + 0.2, cx, cy, cz, camX, camY, camZ);
    }

    public static boolean isBlockEntityOccluded(long posLong, int bx, int by, int bz, double camX, double camY, double camZ) {
        long key = (posLong << 1);
        double cx = bx + 0.5;
        double cy = by + 0.5;
        double cz = bz + 0.5;
        return checkCachedOrTrace(key, bx - 0.15, by - 0.15, bz - 0.15,
                bx + 1.15, by + 1.15, bz + 1.15, cx, cy, cz, camX, camY, camZ);
    }

    private static boolean checkCachedOrTrace(
            long key,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            double cx, double cy, double cz,
            double camX, double camY, double camZ
    ) {
        long now = AdaptiveFpsGovernor.getFrameTimeMs();
        int gen = generation;
        int idx = mix(key) & MASK;

        byte cached = probe(idx, gen, key, now, camX, camY, camZ, cx, cy, cz);
        if (cached != 0) {
            return cached == 2;
        }
        int idx1 = (idx + 1) & MASK;
        cached = probe(idx1, gen, key, now, camX, camY, camZ, cx, cy, cz);
        if (cached != 0) {
            return cached == 2;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return false;
        }

        boolean occluded = traceBoxOccluded(level, camX, camY, camZ,
                minX, minY, minZ, maxX, maxY, maxZ, cx, cy, cz);

        int slot = (GENS[idx] != gen || KEYS[idx] == key || (now - TIMES[idx]) >= TTL_MS) ? idx : idx1;
        KEYS[slot] = key;
        TIMES[slot] = now;
        GENS[slot] = gen;
        CAM_X[slot] = (float) camX;
        CAM_Y[slot] = (float) camY;
        CAM_Z[slot] = (float) camZ;
        TGT_X[slot] = (float) cx;
        TGT_Y[slot] = (float) cy;
        TGT_Z[slot] = (float) cz;
        RESULTS[slot] = (byte) (occluded ? 2 : 1);
        return occluded;
    }

    private static byte probe(int slot, int gen, long key, long now,
                              double camX, double camY, double camZ,
                              double cx, double cy, double cz) {
        if (GENS[slot] != gen || KEYS[slot] != key || (now - TIMES[slot]) >= TTL_MS) {
            return 0;
        }
        double dcx = camX - CAM_X[slot];
        double dcy = camY - CAM_Y[slot];
        double dcz = camZ - CAM_Z[slot];
        if ((dcx * dcx + dcy * dcy + dcz * dcz) > MOVE_TOL_SQ) {
            return 0;
        }
        double dtx = cx - TGT_X[slot];
        double dty = cy - TGT_Y[slot];
        double dtz = cz - TGT_Z[slot];
        if ((dtx * dtx + dty * dty + dtz * dtz) > MOVE_TOL_SQ) {
            return 0;
        }
        return RESULTS[slot];
    }

    /**
     * Traces 5 rays (center + 4 opposing padded AABB corners).
     * Returns true ONLY if ALL 5 rays are completely blocked by solid opaque full cubes!
     */
    private static boolean traceBoxOccluded(
            ClientLevel level,
            double camX, double camY, double camZ,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            double cx, double cy, double cz
    ) {
        ClientChunkCache chunkSource = level.getChunkSource();
        int minBuildY = level.getMinY();
        int maxBuildY = minBuildY + level.getHeight() - 1;

        // Ray 0: Center (fastest early-out when visible!)
        if (!isRayBlocked(chunkSource, level, minBuildY, maxBuildY, camX, camY, camZ, cx, cy, cz)) {
            return false;
        }
        // Ray 1..4: 4 tetrahedral outer corners covering all 3 axes (X, Y, Z)
        if (!isRayBlocked(chunkSource, level, minBuildY, maxBuildY, camX, camY, camZ, minX, maxY, minZ)) {
            return false;
        }
        if (!isRayBlocked(chunkSource, level, minBuildY, maxBuildY, camX, camY, camZ, maxX, maxY, maxZ)) {
            return false;
        }
        if (!isRayBlocked(chunkSource, level, minBuildY, maxBuildY, camX, camY, camZ, minX, minY, maxZ)) {
            return false;
        }
        return isRayBlocked(chunkSource, level, minBuildY, maxBuildY, camX, camY, camZ, maxX, minY, minZ);
    }

    /**
     * Zero-allocation Amanatides-Woo 3D DDA voxel traversal with cached chunk/section pointers.
     */
    private static boolean isRayBlocked(
            ClientChunkCache chunkSource,
            ClientLevel level,
            int minY, int maxY,
            double x0, double y0, double z0,
            double x1, double y1, double z1
    ) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < 9.0) {
            return false;
        }
        double dist = Math.sqrt(distSq);
        double stopDist = dist - 1.35; // Stop well before target's own block!
        if (stopDist <= 1.0) {
            return false;
        }

        double invDist = 1.0 / dist;
        double dirX = dx * invDist;
        double dirY = dy * invDist;
        double dirZ = dz * invDist;

        int bx = Mth.floor(x0);
        int by = Mth.floor(y0);
        int bz = Mth.floor(z0);

        int stepX = dirX >= 0.0 ? 1 : -1;
        int stepY = dirY >= 0.0 ? 1 : -1;
        int stepZ = dirZ >= 0.0 ? 1 : -1;

        double tDeltaX = Math.abs(dirX) > 1.0E-6 ? Math.abs(1.0 / dirX) : 1.0E9;
        double tDeltaY = Math.abs(dirY) > 1.0E-6 ? Math.abs(1.0 / dirY) : 1.0E9;
        double tDeltaZ = Math.abs(dirZ) > 1.0E-6 ? Math.abs(1.0 / dirZ) : 1.0E9;

        double tMaxX = Math.abs(dirX) > 1.0E-6
                ? ((stepX > 0 ? (bx + 1.0 - x0) : (x0 - bx)) * tDeltaX) : 1.0E9;
        double tMaxY = Math.abs(dirY) > 1.0E-6
                ? ((stepY > 0 ? (by + 1.0 - y0) : (y0 - by)) * tDeltaY) : 1.0E9;
        double tMaxZ = Math.abs(dirZ) > 1.0E-6
                ? ((stepZ > 0 ? (bz + 1.0 - z0) : (z0 - bz)) * tDeltaZ) : 1.0E9;

        int lastCx = Integer.MIN_VALUE;
        int lastCz = Integer.MIN_VALUE;
        LevelChunk cachedChunk = null;
        int lastSecIdx = Integer.MIN_VALUE;
        LevelChunkSection cachedSection = null;

        int maxSteps = Math.min(48, (int) (stopDist * 2.0) + 4);
        double t = 0.0;

        for (int step = 0; step < maxSteps; step++) {
            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    t = tMaxX;
                    tMaxX += tDeltaX;
                    bx += stepX;
                } else {
                    t = tMaxZ;
                    tMaxZ += tDeltaZ;
                    bz += stepZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    t = tMaxY;
                    tMaxY += tDeltaY;
                    by += stepY;
                } else {
                    t = tMaxZ;
                    tMaxZ += tDeltaZ;
                    bz += stepZ;
                }
            }

            if (t >= stopDist) {
                return false;
            }
            if (t < 0.75) {
                continue;
            }
            if (by < minY || by > maxY) {
                return false;
            }

            int cx = bx >> 4;
            int cz = bz >> 4;
            if (cx != lastCx || cz != lastCz) {
                cachedChunk = chunkSource.getChunk(cx, cz, ChunkStatus.FULL, false);
                lastCx = cx;
                lastCz = cz;
                lastSecIdx = Integer.MIN_VALUE;
                cachedSection = null;
            }
            if (cachedChunk == null) {
                return false;
            }

            int secIdx = level.getSectionIndex(by);
            if (secIdx != lastSecIdx) {
                cachedSection = cachedChunk.getSection(secIdx);
                lastSecIdx = secIdx;
            }
            if (cachedSection == null || cachedSection.hasOnlyAir()) {
                continue;
            }

            BlockState state = cachedSection.getBlockState(bx & 15, by & 15, bz & 15);
            if (state.canOcclude() && state.isSolidRender()) {
                return true;
            }
        }
        return false;
    }

    private static int mix(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return (int) (z ^ (z >>> 33));
    }
}
