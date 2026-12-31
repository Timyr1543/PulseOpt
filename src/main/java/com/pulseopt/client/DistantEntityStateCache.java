package com.pulseopt.client;

import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;

/**
 * PulseOpt 0.3.0-alpha Render-Thread 1024-Slot 2-Way Temporal EntityRenderState Reuse Cache:
 * At 200-500 FPS, game ticks only run at 20 TPS (10-25 render frames per single game tick!).
 * - Tier 1 (Stationary Mob / ArmorStand / ItemFrame / Painting > 8m, OR stationary on-ground ItemEntity > 6m):
 *   Reuses the exact EntityRenderState within the same game tick while advancing ageInTicks smoothly
 *   (so dropped items keep 500 FPS smooth spin & bob with 0.00% visual difference!).
 * - Tier 2 (Distant moving Mob > 18m):
 *   Reuses the EntityRenderState within the same game tick while smoothly interpolating x/y/z & ageInTicks every frame!
 *   Zero position stutter, instant refresh on hurt/death/fire/glow/crosshair/stack-merge/new tick!
 */
public final class DistantEntityStateCache {
    private static final int CAP = 1024;
    private static final int MASK = CAP - 1;
    private static final long TTL_MS = 48L;

    private static final int[] IDS = new int[CAP];
    private static final Entity[] ENTITIES = new Entity[CAP];
    private static final int[] TICK_COUNTS = new int[CAP];
    private static final long[] TIMESTAMPS = new long[CAP];
    private static final ItemStack[] EXTRA_STACKS = new ItemStack[CAP];
    private static final int[] EXTRA_COUNTS = new int[CAP];
    private static final EntityRenderState[] STATES = new EntityRenderState[CAP];

    static {
        Arrays.fill(IDS, Integer.MIN_VALUE);
    }

    private DistantEntityStateCache() {
    }

    public static boolean isEligible(Entity entity, Entity crosshairPick, double distSq) {
        if (entity == null || entity == crosshairPick
                || entity.isPassenger() || entity.isVehicle()
                || entity.isOnFire() || entity.isCurrentlyGlowing()
                || entity.tickCount <= 0) {
            return false;
        }
        if (entity instanceof ItemEntity item) {
            return distSq > 4.0 && item.onGround()
                    && item.getX() == item.xOld && item.getY() == item.yOld && item.getZ() == item.zOld;
        }
        if (entity instanceof ItemFrame || entity instanceof Painting) {
            return true;
        }
        if (entity instanceof ArmorStand stand) {
            return stand.hurtTime == 0 && stand.deathTime == 0
                    && stand.getX() == stand.xOld && stand.getY() == stand.yOld && stand.getZ() == stand.zOld
                    && stand.getYRot() == stand.yRotO;
        }
        if (entity instanceof Display disp) {
            return distSq > 4.0
                    && disp.getX() == disp.xOld && disp.getY() == disp.yOld && disp.getZ() == disp.zOld
                    && disp.getYRot() == disp.yRotO && disp.getXRot() == disp.xRotO;
        }
        if (entity instanceof RemotePlayer rp) {
            return distSq > 36.0
                    && rp.hurtTime == 0 && rp.deathTime == 0 && !rp.swinging && !rp.isUsingItem()
                    && rp.getX() == rp.xOld && rp.getY() == rp.yOld && rp.getZ() == rp.zOld
                    && rp.getYRot() == rp.yRotO && rp.getXRot() == rp.xRotO
                    && rp.yHeadRot == rp.yHeadRotO && rp.yBodyRot == rp.yBodyRotO
                    && rp.walkAnimation.speed() < 0.01F;
        }
        if (entity instanceof Mob mob) {
            if (mob instanceof EnderDragon || mob instanceof WitherBoss) {
                return false;
            }
            if (mob.hurtTime > 0 || mob.deathTime > 0 || mob.isLeashed() || mob.swinging) {
                return false;
            }
            // Tier 1: Stationary mob > 4m -> 100% pixel-identical within same tick!
            if (distSq > 16.0
                    && mob.getX() == mob.xOld && mob.getY() == mob.yOld && mob.getZ() == mob.zOld
                    && mob.getYRot() == mob.yRotO && mob.getXRot() == mob.xRotO
                    && mob.yHeadRot == mob.yHeadRotO && mob.yBodyRot == mob.yBodyRotO
                    && mob.walkAnimation.speed() < 0.01F) {
                return true;
            }
            // Tier 2: Distant moving mob > 18m (or > 22m on ENGINE) -> x/y/z smoothly lerped every frame!
            return distSq > FrameThresholds.temporalEntityDistSq;
        }
        return false;
    }

    public static EntityRenderState get(Entity entity, float partialTick, double distSq, long nowMs) {
        int id = entity.getId();
        int idx0 = mix(id) & MASK;
        EntityRenderState state = checkSlot(idx0, id, entity, nowMs);
        if (state == null) {
            state = checkSlot((idx0 + 1) & MASK, id, entity, nowMs);
            if (state == null) {
                return null;
            }
        }

        // Keep exact smooth per-frame position, ageInTicks (smooth item spin/bob!), and camera distance!
        double curX = entity.getX();
        double curY = entity.getY();
        double curZ = entity.getZ();
        state.x = (curX == entity.xOld) ? curX : Mth.lerp(partialTick, entity.xOld, curX);
        state.y = (curY == entity.yOld) ? curY : Mth.lerp(partialTick, entity.yOld, curY);
        state.z = (curZ == entity.zOld) ? curZ : Mth.lerp(partialTick, entity.zOld, curZ);
        state.ageInTicks = entity.tickCount + partialTick;
        state.distanceToCameraSq = distSq;
        return state;
    }

    private static EntityRenderState checkSlot(int slot, int id, Entity entity, long nowMs) {
        if (IDS[slot] != id || ENTITIES[slot] != entity) {
            return null;
        }
        EntityRenderState state = STATES[slot];
        if (state == null || TICK_COUNTS[slot] != entity.tickCount || (nowMs - TIMESTAMPS[slot]) >= TTL_MS) {
            return null;
        }
        if (entity instanceof ItemEntity item) {
            ItemStack st = item.getItem();
            if (EXTRA_STACKS[slot] != st || EXTRA_COUNTS[slot] != st.getCount()) {
                return null;
            }
        } else if (entity instanceof ItemFrame frame) {
            ItemStack st = frame.getItem();
            if (EXTRA_STACKS[slot] != st || EXTRA_COUNTS[slot] != frame.getRotation()) {
                return null;
            }
        } else if (entity instanceof RemotePlayer rp) {
            if (EXTRA_STACKS[slot] != rp.getMainHandItem() || EXTRA_COUNTS[slot] != rp.getPose().ordinal()) {
                return null;
            }
        }
        return state;
    }

    public static void put(Entity entity, EntityRenderState state, long nowMs) {
        if (state == null || state.appearsGlowing() || state.displayFireAnimation || state.leashStates != null) {
            return;
        }
        int id = entity.getId();
        int idx0 = mix(id) & MASK;
        int slot;
        if (IDS[idx0] == id || IDS[idx0] == Integer.MIN_VALUE || (nowMs - TIMESTAMPS[idx0]) >= TTL_MS) {
            slot = idx0;
        } else {
            slot = (idx0 + 1) & MASK;
        }
        IDS[slot] = id;
        ENTITIES[slot] = entity;
        TICK_COUNTS[slot] = entity.tickCount;
        TIMESTAMPS[slot] = nowMs;
        if (entity instanceof ItemEntity item) {
            ItemStack st = item.getItem();
            EXTRA_STACKS[slot] = st;
            EXTRA_COUNTS[slot] = st.getCount();
        } else if (entity instanceof ItemFrame frame) {
            EXTRA_STACKS[slot] = frame.getItem();
            EXTRA_COUNTS[slot] = frame.getRotation();
        } else if (entity instanceof RemotePlayer rp) {
            EXTRA_STACKS[slot] = rp.getMainHandItem();
            EXTRA_COUNTS[slot] = rp.getPose().ordinal();
        } else {
            EXTRA_STACKS[slot] = null;
            EXTRA_COUNTS[slot] = 0;
        }
        STATES[slot] = state;
    }

    public static void clearNow() {
        Arrays.fill(IDS, Integer.MIN_VALUE);
        Arrays.fill(ENTITIES, null);
        Arrays.fill(EXTRA_STACKS, null);
        Arrays.fill(STATES, null);
    }

    private static int mix(int x) {
        x ^= (x >>> 16);
        x *= 0x7feb352d;
        x ^= (x >>> 15);
        return x;
    }
}
