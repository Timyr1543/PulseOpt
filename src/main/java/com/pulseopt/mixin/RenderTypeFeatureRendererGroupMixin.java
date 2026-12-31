package com.pulseopt.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.pulseopt.client.FrameThresholds;
import com.pulseopt.client.RenderTypeGroupAccess;
import com.pulseopt.client.RenderTypeGroupState;
import com.pulseopt.stats.PulseOptStats;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * PURE ENGINE PRE-PREPARE O(1) RENDER-TYPE BUCKET CACHE (0.3.0-alpha):
 * Vanilla RenderTypeFeatureRenderer$Group.getOrAddDraw() calls renderType.prepare() BEFORE checking whether
 * this RenderType already has a Draw in this Group — allocating ImmutableList, 3x PreparedRenderType.Texture,
 * TextureManager HashMap lookups, Matrix4f copy, DynamicUniforms$Transform UBO slice, ScissorState, and
 * PreparedRenderType — ONLY to throw them all away when List.indexOf(prepared) finds an existing Draw!
 *
 * This upgraded mixin:
 * 1. Checks a 2-slot inline identity cache + lazy Reference2ObjectOpenHashMap<RenderType, Draw> BEFORE
 *    calling renderType.prepare() (eliminating 100% of repeat prepare() + DynamicTransforms UBO churn!).
 * 2. Falls back to an O(1) Object2IntOpenHashMap<PreparedRenderType> on identity miss to merge distinct
 *    RenderType instances that prepare to identical PreparedRenderTypes!
 * Works seamlessly with ImmediatelyFast, Sodium, Iris, and ZakoOpt!
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
public abstract class RenderTypeFeatureRendererGroupMixin implements RenderTypeGroupAccess {
    @Shadow
    @Final
    private StagedVertexBuffer stagedBuffer;
    @Shadow
    @Final
    private boolean canReorder;
    @Shadow
    @Final
    private List<StagedVertexBuffer.Draw> draws;
    @Shadow
    @Final
    private List<PreparedRenderType> drawRenderTypes;

    @Unique
    private Matrix4f pulseopt$cachedMv;
    @Unique
    private RenderType pulseopt$rt0;
    @Unique
    private StagedVertexBuffer.Draw pulseopt$draw0;
    @Unique
    private RenderType pulseopt$rt1;
    @Unique
    private StagedVertexBuffer.Draw pulseopt$draw1;
    @Unique
    private Reference2ObjectOpenHashMap<RenderType, StagedVertexBuffer.Draw> pulseopt$rtByIdentity;
    @Unique
    private Object2IntOpenHashMap<PreparedRenderType> pulseopt$rtByPrepared;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void pulseopt$recordReorderability(StagedVertexBuffer buf, boolean reorder, CallbackInfo ci) {
        RenderTypeGroupState.lastCreatedCanReorder = this.canReorder;
    }

    @Override
    public boolean pulseopt$canReorder() {
        return this.canReorder;
    }

    @Override
    public List<StagedVertexBuffer.Draw> pulseopt$draws() {
        return this.draws;
    }

    @Override
    public List<PreparedRenderType> pulseopt$drawRenderTypes() {
        return this.drawRenderTypes;
    }

    @WrapMethod(method = "getOrAddDraw")
    private StagedVertexBuffer.Draw pulseopt$fastGetOrAddDraw(
            RenderType renderType,
            Operation<StagedVertexBuffer.Draw> original
    ) {
        if (!FrameThresholds.enabled || !FrameThresholds.fastFeaturePipeline
                || !this.canReorder || renderType == null || renderType.getClass() != RenderType.class) {
            return original.call(renderType);
        }

        boolean canConsolidate = renderType.canConsolidateConsecutiveGeometry();
        boolean scissorOn = false;
        Matrix4f currentMv = null;
        if (canConsolidate) {
            scissorOn = RenderSystem.getScissorStateForRenderTypeDraws().enabled();
            if (!scissorOn) {
                currentMv = RenderSystem.getModelViewStack();
                Matrix4f cachedMv = this.pulseopt$cachedMv;
                if (cachedMv != null && cachedMv.equals(currentMv)) {
                    // Fast inline 2-slot identity hit BEFORE renderType.prepare()!
                    if (renderType == this.pulseopt$rt0) {
                        PulseOptStats.RENDER_TYPE_PREP_SAVED.inc();
                        return this.pulseopt$draw0;
                    }
                    if (renderType == this.pulseopt$rt1) {
                        PulseOptStats.RENDER_TYPE_PREP_SAVED.inc();
                        return this.pulseopt$draw1;
                    }
                    Reference2ObjectOpenHashMap<RenderType, StagedVertexBuffer.Draw> idMap = this.pulseopt$rtByIdentity;
                    if (idMap != null) {
                        StagedVertexBuffer.Draw hit = idMap.get(renderType);
                        if (hit != null) {
                            PulseOptStats.RENDER_TYPE_PREP_SAVED.inc();
                            return hit;
                        }
                    }
                }
            }
        }

        PreparedRenderType prepared = renderType.prepare();
        if (canConsolidate) {
            int existingCount = this.drawRenderTypes.size();
            Object2IntOpenHashMap<PreparedRenderType> prepMap = this.pulseopt$rtByPrepared;
            if (prepMap != null) {
                int idx = prepMap.getInt(prepared);
                if (idx != -1) {
                    StagedVertexBuffer.Draw existing = this.draws.get(idx);
                    if (!scissorOn) {
                        pulseopt$rememberIdentity(renderType, existing, currentMv);
                    }
                    PulseOptStats.FEATURE_VERTS_FAST.inc();
                    return existing;
                }
            } else if (existingCount < 6) {
                for (int i = 0; i < existingCount; i++) {
                    if (prepared.equals(this.drawRenderTypes.get(i))) {
                        StagedVertexBuffer.Draw existing = this.draws.get(i);
                        if (!scissorOn) {
                            pulseopt$rememberIdentity(renderType, existing, currentMv);
                        }
                        PulseOptStats.FEATURE_VERTS_FAST.inc();
                        return existing;
                    }
                }
            } else {
                prepMap = new Object2IntOpenHashMap<>(16);
                prepMap.defaultReturnValue(-1);
                for (int i = 0; i < existingCount; i++) {
                    prepMap.putIfAbsent(this.drawRenderTypes.get(i), i);
                }
                this.pulseopt$rtByPrepared = prepMap;
                int idx = prepMap.getInt(prepared);
                if (idx != -1) {
                    StagedVertexBuffer.Draw existing = this.draws.get(idx);
                    if (!scissorOn) {
                        pulseopt$rememberIdentity(renderType, existing, currentMv);
                    }
                    PulseOptStats.FEATURE_VERTS_FAST.inc();
                    return existing;
                }
            }
        }

        VertexSorting sorting = renderType.sortOnUpload() ? RenderSystem.getProjectionType().vertexSorting() : null;
        StagedVertexBuffer.Draw draw = this.stagedBuffer.appendDraw(renderType.format(), renderType.primitiveTopology(), sorting);
        int newIdx = this.draws.size();
        this.draws.add(draw);
        this.drawRenderTypes.add(prepared);
        if (canConsolidate) {
            if (!scissorOn) {
                pulseopt$rememberIdentity(renderType, draw, currentMv);
            }
            if (this.pulseopt$rtByPrepared != null) {
                this.pulseopt$rtByPrepared.putIfAbsent(prepared, newIdx);
            }
        }
        return draw;
    }

    @Unique
    private void pulseopt$rememberIdentity(RenderType rt, StagedVertexBuffer.Draw draw, Matrix4f currentMv) {
        if (currentMv == null) {
            return;
        }
        if (this.pulseopt$cachedMv == null) {
            this.pulseopt$cachedMv = new Matrix4f(currentMv);
        } else if (!this.pulseopt$cachedMv.equals(currentMv)) {
            return;
        }
        if (this.pulseopt$rt0 == null) {
            this.pulseopt$rt0 = rt;
            this.pulseopt$draw0 = draw;
            return;
        }
        if (this.pulseopt$rt1 == null) {
            this.pulseopt$rt1 = rt;
            this.pulseopt$draw1 = draw;
            return;
        }
        Reference2ObjectOpenHashMap<RenderType, StagedVertexBuffer.Draw> map = this.pulseopt$rtByIdentity;
        if (map == null) {
            map = new Reference2ObjectOpenHashMap<>(16);
            this.pulseopt$rtByIdentity = map;
        }
        map.put(rt, draw);
    }
}
