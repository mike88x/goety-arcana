package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.OmniforgeRevenantModel;
import com.goetyarcana.entity.OmniforgeAttack;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TODO 10 终极 Boss「万法织骸（Omniforge Revenant）」电影级原生 3D 渲染器。
 * <p>纯原生 MC 1.20.1：全彩自发光走 entityTranslucentEmissive，地面法阵/吸扯光柱/锁链/爆发光柱均走 entityTranslucent，
 * 零字节码注入、零自定义着色器、零加法混合、零眼部渲染层、零关闭混合。</p>
 */
public final class OmniforgeRenderer extends MobRenderer<OmniforgeRevenantEntity, OmniforgeRevenantModel> {

    private static final ResourceLocation BASE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_revenant.png");
    private static final ResourceLocation GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_revenant_glow.png");
    private static final ResourceLocation ATLAS_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_vfx_atlas.png");

    // 1024x512 (8x4) 魔法特效图集索引（与 OmniforgeAttackVfx 严格一致）
    private static final int T_RUNE_RING = 0;
    private static final int T_CRYSTAL_FACET = 4;
    private static final int T_RUNE_BEAM = 5;
    private static final int T_FROST_CURTAIN = 12;
    private static final int T_MAGMA_CURTAIN = 13;
    private static final int T_WIND_CURTAIN = 14;
    private static final int T_VOID_VORTEX = 17;
    private static final int T_ERASURE_CURTAIN = 20;
    private static final int T_JUDGMENT_SEAL = 25;
    private static final int T_FORGED_CHAIN = 28;
    private static final int T_ANCHOR_PYLON = 29;
    private static final float PAD_U = 3.0F / 1024.0F;
    private static final float PAD_V = 3.0F / 512.0F;
    private static final float WU = (3 * 128 + 64) / 1024.0F;
    private static final float WV = (3 * 128 + 64) / 512.0F;

    private static final int[] SCHOOL_RGB = {
            0x98EAFF, 0x66E8A2, 0xFF7636, 0xB87AE0, 0x7AD4FF, 0xD698FF,
            0xCCF6EE, 0x76DEFF, 0x3E9EDA, 0x78E060, 0xB052F2
    };

    private static final int RING_SEGS = 44;
    private static final int BURST_DURATION = 14;
    private static final double BANISH_LIFT_MAX = 3.15D;

    /** 客户端零网络包追踪：检测招式结算瞬间并在所有 Zone 触发立体光柱/冲击波爆发。 */
    private static final class BurstTracker {
        int lastAttackId;
        int lastAttackTick;
        Vec3 lastAim = Vec3.ZERO;
        OmniforgeAttack burstAttack;
        Vec3 burstAim = Vec3.ZERO;
        int burstStartTick = -999;
    }

    /** 客户端零网络包追踪：两段式无缝转场阶段（自动兼容旧 40t 与新 90t 后端）。 */
    private static final class TransitionTracker {
        int lastCombatPhase = 1;
        int lastState = -1;
        int lastPhase = -1;
        float preStartAge = 0.0F;
        float postStartAge = 0.0F;
    }

    private static final Map<Integer, BurstTracker> TRACKERS = new ConcurrentHashMap<>();
    private static final Map<Integer, TransitionTracker> TRANS_TRACKERS = new ConcurrentHashMap<>();

    public OmniforgeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new OmniforgeRevenantModel(bakeOrFallback(ctx)), 1.35F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, OmniforgeRevenantEntity entity,
                               float limbSwing, float limbSwingAmount, float partialTick,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                float alpha = entity.state() == OmniforgeRevenantEntity.BANISHING
                        ? Mth.clamp(1.0F - ((entity.actionTick() + partialTick) - 108.0F) / 30.0F, 0.12F, 1.0F)
                        : 0.96F;
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(GLOW_TEX));
                this.getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    private static ModelPart bakeOrFallback(EntityRendererProvider.Context ctx) {
        try {
            return ctx.bakeLayer(OmniforgeRevenantModel.LAYER_LOCATION);
        } catch (Throwable ignored) {
            return OmniforgeRevenantModel.createBodyLayer().bakeRoot();
        }
    }

    private static float easeInOutCubic(float t) {
        float c = Mth.clamp(t, 0.0F, 1.0F);
        return c < 0.5F ? 4.0F * c * c * c : 1.0F - (float) Math.pow(-2.0F * c + 2.0F, 3.0D) / 2.0F;
    }

    private static float smoothstep(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static float easeOutCubic(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutBack(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return 1.0F + c3 * (float) Math.pow(x - 1.0F, 3.0D) + c1 * (float) Math.pow(x - 1.0F, 2.0D);
    }

    private static double computeBanishLift(float progress) {
        return smoothstep(Mth.clamp(progress / 0.85F, 0.0F, 1.0F)) * BANISH_LIFT_MAX;
    }

    private static double computeIntroLift(float smoothTick) {
        float p = Mth.clamp(smoothTick / 48.0F, 0.0F, 1.0F);
        return (1.0F - easeOutCubic(p)) * 4.2D;
    }

    private static TransitionTracker updateTransitionTracker(OmniforgeRevenantEntity entity, float time) {
        TransitionTracker tt = TRANS_TRACKERS.computeIfAbsent(entity.getId(), k -> new TransitionTracker());
        int st = entity.state();
        int ph = Mth.clamp(entity.phase(), 1, 8);
        if (st != OmniforgeRevenantEntity.TRANSITION) {
            tt.lastCombatPhase = ph;
        } else {
            if (tt.lastState != OmniforgeRevenantEntity.TRANSITION) {
                tt.preStartAge = time;
                tt.postStartAge = time;
            } else if (ph != tt.lastPhase) {
                tt.postStartAge = time;
            }
        }
        tt.lastState = st;
        tt.lastPhase = ph;
        if (TRANS_TRACKERS.size() > 16) {
            TRANS_TRACKERS.entrySet().removeIf(e -> Math.abs(time - e.getValue().postStartAge) > 1200.0F && e.getKey() != entity.getId());
        }
        return tt;
    }

    @Override
    protected float getFlipDegrees(OmniforgeRevenantEntity entity) {
        return 0.0F;
    }

    @Override
    protected void scale(OmniforgeRevenantEntity entity, PoseStack ps, float partialTick) {
        float s = 1.28F;
        float time = entity.tickCount + partialTick;
        float smoothTick = entity.actionTick() + partialTick;
        int state = entity.state();
        if (state == OmniforgeRevenantEntity.INTRO) {
            // 前 18t 从 0.18x 星核膨胀成形，0..48t 从高空 +4.2 格平滑压降（负 Y 为向上！）
            float grow = easeOutCubic(Mth.clamp(smoothTick / 18.0F, 0.0F, 1.0F));
            float introScale = Mth.lerp(grow, 0.18F, 1.0F);
            double introLift = computeIntroLift(smoothTick);
            if (smoothTick >= 115.0F && smoothTick <= 140.0F) {
                float pulse = Mth.sin((smoothTick - 115.0F) / 25.0F * (float) Math.PI);
                introScale *= 1.0F + 0.09F * pulse;
            }
            ps.translate(0.0D, -introLift, 0.0D);
            ps.scale(s * introScale, s * introScale, s * introScale);
            return;
        }
        if (state == OmniforgeRevenantEntity.TRANSITION) {
            TransitionTracker tt = updateTransitionTracker(entity, time);
            boolean preSwitch = (entity.phase() == tt.lastCombatPhase);
            if (preSwitch) {
                float p = Mth.clamp((time - tt.preStartAge) / 45.0F, 0.0F, 1.0F);
                double liftY = smoothstep(p) * 1.65D;
                float collapse = p > 0.72F ? Mth.clamp((p - 0.72F) / 0.28F, 0.0F, 1.0F) : 0.0F;
                float sc = Mth.lerp(collapse * collapse, 1.0F, 0.26F)
                        * (1.0F + Mth.sin(time * 0.65F) * 0.04F);
                ps.translate(0.0D, -liftY, 0.0D);
                ps.scale(s * sc, s * sc, s * sc);
            } else {
                float elapsedPost = Math.max(0.0F, time - tt.postStartAge);
                float openP = Mth.clamp(elapsedPost / 18.0F, 0.0F, 1.0F);
                float settleP = Mth.clamp((elapsedPost - 18.0F) / 27.0F, 0.0F, 1.0F);
                float burstScale = elapsedPost <= 18.0F
                        ? Mth.lerp(easeOutBack(openP), 0.24F, 1.14F)
                        : Mth.lerp(smoothstep(settleP), 1.14F, 1.0F);
                double liftY = (1.0F - smoothstep(Mth.clamp(elapsedPost / 38.0F, 0.0F, 1.0F))) * 1.65D;
                ps.translate(0.0D, -liftY, 0.0D);
                ps.scale(s * burstScale, s * burstScale, s * burstScale);
            }
            return;
        } else if (state == OmniforgeRevenantEntity.BANISHING) {
            float p = Mth.clamp(smoothTick / 140.0F, 0.0F, 1.0F);
            double liftY = computeBanishLift(p);
            // 【关键修复】LivingEntityRenderer 在 scale() 前已执行 scale(-1, -1, 1)，负 Y 才是向上升空！
            ps.translate(0.0D, -liftY, 0.0D);
            if (p <= 0.72F) {
                float tremble = 1.0F + Mth.sin(time * 0.9F) * 0.025F;
                ps.scale(s * tremble, s * (2.0F - tremble), s * tremble);
            } else {
                float collapse = Mth.clamp((p - 0.72F) / 0.28F, 0.0F, 1.0F);
                float xzScale = Mth.lerp(collapse * collapse, 1.0F, 0.06F);
                float yStretch = collapse < 0.55F
                        ? Mth.lerp(collapse / 0.55F, 1.0F, 1.45F)
                        : Mth.lerp((collapse - 0.55F) / 0.45F, 1.45F, 0.08F);
                ps.scale(s * xzScale, s * yStretch, s * xzScale);
            }
            return;
        }
        ps.scale(s, s, s);
    }

    @Override
    public void render(OmniforgeRevenantEntity entity, float entityYaw, float partialTick, PoseStack ps,
                       MultiBufferSource buf, int packedLight) {
        super.render(entity, entityYaw, partialTick, ps, buf, packedLight);

        updateBurstTracker(entity);
        float time = entity.tickCount + partialTick;
        int state = entity.state();

        if (OmniforgeAttackVfx.isEmpowered(entity) && state != OmniforgeRevenantEntity.BANISHING) {
            OmniforgeAttackVfx.renderEmpoweredAura(entity, time, ps, buf);
        }

        if (state == OmniforgeRevenantEntity.INTRO) {
            renderIntroRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.TRANSITION) {
            renderTransitionRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.BANISHING) {
            renderBanishRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.COMBAT) {
            OmniforgeAttackVfx.renderGuardLinkAndBanner(entity, partialTick, time, ps, buf);
            OmniforgeAttack atk = entity.attack();
            if (atk != null) {
                OmniforgeAttackVfx.renderActive(entity, atk, partialTick, time, ps, buf);
            }
        }

        // 招式结算后的立体爆发光柱与扩散冲击波
        renderAttackBursts(entity, partialTick, time, ps, buf);

        // 共鸣光柱：V3.1 11 派系专属 3D 借律圣物祭坛
        Optional<BlockPos> colOpt = entity.column();
        if (colOpt.isPresent()) {
            OmniforgeAttackVfx.renderResonanceColumn(entity, colOpt.get(), partialTick, time, ps, buf);
        }
    }

    private void updateBurstTracker(OmniforgeRevenantEntity entity) {
        BurstTracker tr = TRACKERS.computeIfAbsent(entity.getId(), k -> new BurstTracker());
        if (entity.tickCount < tr.lastAttackTick) {
            tr.burstStartTick = -999;
        }
        OmniforgeAttack cur = entity.state() == OmniforgeRevenantEntity.COMBAT ? entity.attack() : null;
        int curId = cur == null ? 0 : cur.id;
        int curTick = entity.actionTick();
        if (tr.lastAttackId > 0 && curId != tr.lastAttackId) {
            OmniforgeAttack prev = OmniforgeAttack.byId(tr.lastAttackId);
            if (prev != null && tr.lastAttackTick >= Math.max(1, prev.windup - 2)) {
                tr.burstAttack = prev;
                tr.burstAim = tr.lastAim;
                tr.burstStartTick = entity.tickCount;
            }
        }
        tr.lastAttackId = curId;
        tr.lastAttackTick = curTick;
        if (cur != null) {
            tr.lastAim = entity.aim();
        }
        if (TRACKERS.size() > 16) {
            TRACKERS.entrySet().removeIf(e -> entity.tickCount - e.getValue().burstStartTick > 200);
        }
    }

    /**
     * V3.3 庞大开场仪式（两档兼容旧 60t / 新 160t）：
     * 3 层高精图集星渊巨阵（14.0F）+ 26 格符文流光光柱 + 8 座 3D 锚桩与锻造锁链汇聚
     * + 11 派系律法星晶符印环 + 无缝苍青气浪冲击波。
     */
    private void renderIntroRitual(OmniforgeRevenantEntity entity, float partialTick, float time,
                                   PoseStack ps, MultiBufferSource buf) {
        float t = entity.actionTick() + partialTick;
        float openP = smoothstep(Mth.clamp(t / 40.0F, 0.0F, 1.0F));
        float tailFade = t > 142.0F ? Mth.clamp(1.0F - (t - 142.0F) / 18.0F, 0.0F, 1.0F) : 1.0F;
        float fade = Mth.clamp(t / 10.0F, 0.0F, 1.0F) * tailFade;
        float introLift = (float) computeIntroLift(t);
        float coreY = 2.6F + introLift;

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 1. 3 层逆转高精图集星渊召唤巨阵（最大外环半径 14.0F）
        float rOuter = Mth.lerp(openP, 2.4F, 14.0F);
        float rMid = Mth.lerp(openP, 1.6F, 9.2F);
        float rIn = Mth.lerp(openP, 1.0F, 4.5F);
        drawAtlasGroundTile(vc, mat, 0, 0.07F, 0, rOuter, time * 0.018F, T_RUNE_RING, 0.62F, 0.90F, 1.0F, 0.86F * fade);
        drawAtlasGroundTile(vc, mat, 0, 0.09F, 0, rMid, -time * 0.026F, T_JUDGMENT_SEAL, 0.84F, 0.68F, 1.0F, 0.78F * fade);
        drawAtlasGroundTile(vc, mat, 0, 0.11F, 0, rIn, time * 0.042F, T_VOID_VORTEX, 0.66F, 0.86F, 1.0F, 0.82F * fade);

        // 2. 26 格高双层符文流光聚能光柱（T_RUNE_BEAM，告别纯色硬筒）
        float beamFocus = t > 118.0F ? Mth.clamp((t - 118.0F) / 22.0F, 0.0F, 1.0F) : 0.0F;
        float beamOuterR = Mth.lerp(openP, 0.9F, 2.4F) * (1.0F - beamFocus * 0.35F);
        float beamCoreR = Mth.lerp(openP, 0.35F, 0.95F) * (1.0F + beamFocus * 0.25F);
        drawAtlasBeam(vc, mat, 0, 0.08F, 0, beamOuterR, 26.0F, time * 0.045F, 0.56F, 0.88F, 1.0F, 0.56F * fade);
        drawAtlasBeam(vc, mat, 0, 0.08F, 0, beamCoreR, 26.0F, -time * 0.085F, 0.92F, 0.98F, 1.0F, 0.72F * fade);

        // 3. 8 座外围 3D 符文锚桩 (r=13.0F) + 90° 互锁锻造能量锁链汇聚高空 Boss 凝核
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + time * 0.008F;
            float sx = Mth.cos(ang) * 13.0F;
            float sz = Mth.sin(ang) * 13.0F;
            drawAnchorPylon(vc, mat, sx, 0.06F, sz, 2.3F * openP + 0.3F, time + i, 0.62F, 0.90F, 1.0F, 0.92F * fade);
            float tx = Mth.cos(ang) * 0.75F;
            float tz = Mth.sin(ang) * 0.75F;
            boolean cyan = (i % 2 == 0);
            drawForgedChain(vc, mat, sx, 2.1F * openP + 0.2F, sz, tx, coreY, tz,
                    0.28F, 0.96F, 1.1F, time, i,
                    cyan ? 0.68F : 0.86F, cyan ? 0.94F : 0.72F, 1.0F, 0.92F * fade * openP);
        }

        // 4. 11 派系律法星晶符印环：围绕 Boss 公转并随开场进度逐步吸合入体
        float absorb = smoothstep(Mth.clamp((t - 60.0F) / 70.0F, 0.0F, 1.0F));
        float sigilR = Mth.lerp(absorb, 5.2F * openP + 0.8F, 0.85F);
        float sigilA = (1.0F - absorb * 0.55F) * fade * openP;
        if (sigilA > 0.04F) {
            for (int i = 0; i < 11; i++) {
                float ang = i * (Mth.TWO_PI / 11.0F) + time * (0.04F + absorb * 0.09F);
                float sx = Mth.cos(ang) * sigilR;
                float sz = Mth.sin(ang) * sigilR;
                float sy = coreY + Mth.sin(time * 0.08F + i * 0.9F) * 0.65F * (1.0F - absorb);
                int rgb = SCHOOL_RGB[i];
                drawAtlasCrystal(vc, mat, sx, sy, sz, 0.44F, time * 0.12F + i,
                        ((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, sigilA);
            }
        }

        // 5. 苍月威压无缝冲击波（兼容 48..60t 旧后端与 118..156t 新后端高潮）
        float waveP = -1.0F;
        if (t >= 118.0F && t <= 156.0F) {
            waveP = (t - 118.0F) / 38.0F;
        } else if (t >= 48.0F && t <= 60.0F) {
            waveP = (t - 48.0F) / 12.0F;
        }
        if (waveP >= 0.0F) {
            float wr = Mth.lerp(easeOutCubic(waveP), 1.6F, 28.0F);
            float wa = (1.0F - waveP) * 0.92F;
            drawAtlasGroundTile(vc, mat, 0, 0.14F, 0, wr, -time * 0.02F, T_RUNE_RING, 0.84F, 0.96F, 1.0F, wa);
            drawAtlasCurtainWall(vc, mat, 0, 0.10F, 0, wr, 3.6F * (1.0F - waveP * 0.4F),
                    T_WIND_CURTAIN, time * 0.04F, 0.72F, 0.94F, 1.0F, wa * 0.78F, 32);
        }
        ps.popPose();
    }

    /**
     * V4.6 90t 三幕折界空间重构过场（严格单次 buf.getBuffer，零白块贴图）：
     * - 第一幕 (preSwitch 0..44t)：旧界帷幕由外向内倒吸 (28 -> 1.4) + 8 柱螺旋收拢进奇点
     * - 第二幕 (postSwitch 45..55t)：折界奇点缝合爆裂 + 8 晶面星芒爆射
     * - 第三幕 (postSwitch 45..90t)：7 阶段专属配色新界帷幕横扫展开 (1.4 -> 31.0)
     */
    private void renderTransitionRitual(OmniforgeRevenantEntity entity, float partialTick, float time,
                                        PoseStack ps, MultiBufferSource buf) {
        TransitionTracker tt = updateTransitionTracker(entity, time);
        boolean preSwitch = (entity.phase() == tt.lastCombatPhase);
        float p = preSwitch
                ? Mth.clamp((time - tt.preStartAge) / 45.0F, 0.0F, 1.0F)
                : Mth.clamp((time - tt.postStartAge) / 45.0F, 0.0F, 1.0F);
        float env = preSwitch ? (0.35F + 0.65F * p) : (1.0F - smoothstep(p));
        int phase = Mth.clamp(entity.phase(), 1, 8);
        // 7 阶段专属折界配色与帷幕图块
        float rA = 0.38F, gA = 0.96F, bA = 0.68F;
        float rB = 0.74F, gB = 0.96F, bB = 0.88F;
        int curtainTile = T_WIND_CURTAIN;
        if (phase >= 8) {
            rA = 0.98F; gA = 0.26F; bA = 0.44F;
            rB = 1.00F; gB = 0.86F; bB = 0.44F;
            curtainTile = T_ERASURE_CURTAIN;
        } else if (phase == 7) {
            rA = 0.30F; gA = 0.54F; bA = 1.00F;
            rB = 0.62F; gB = 0.34F; bB = 1.00F;
            curtainTile = T_FROST_CURTAIN;
        } else if (phase == 6) {
            rA = 0.58F; gA = 0.92F; bA = 1.00F;
            rB = 1.00F; gB = 0.92F; bB = 0.50F;
            curtainTile = T_FROST_CURTAIN;
        } else if (phase == 5) {
            rA = 0.44F; gA = 0.88F; bA = 1.00F;
            rB = 1.00F; gB = 0.48F; bB = 0.24F;
            curtainTile = T_MAGMA_CURTAIN;
        } else if (phase == 4) {
            rA = 0.52F; gA = 0.92F; bA = 0.38F;
            rB = 0.80F; gB = 0.52F; bB = 1.00F;
            curtainTile = T_WIND_CURTAIN;
        } else if (phase == 3) {
            rA = 0.84F; gA = 0.36F; bA = 0.98F;
            rB = 0.98F; gB = 0.80F; bB = 0.42F;
            curtainTile = T_WIND_CURTAIN;
        }

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        float liftY = preSwitch ? smoothstep(p) * 1.65F : (1.0F - smoothstep(Mth.clamp(p / 0.85F, 0.0F, 1.0F))) * 1.65F;
        float coreY = 1.9F + liftY;

        if (preSwitch) {
            // 第一幕：旧界倒吸收缩 (28.0F -> 1.4F)
            float waveR = Mth.lerp(easeInOutCubic(p), 28.0F, 1.4F);
            float waveAlpha = Mth.sin(p * (float) Math.PI) * 0.88F;
            drawAtlasGroundTile(vc, mat, 0, 0.13F, 0, waveR, -time * 0.036F, T_VOID_VORTEX, rA, gA, bA, waveAlpha * 0.86F);
            drawAtlasCurtainWall(vc, mat, 0, 0.10F, 0, waveR, 5.2F * (0.45F + 0.55F * p),
                    curtainTile, -time * 0.042F, rA, gA, bA, waveAlpha * 0.78F, 32);

            float cocoonR = Mth.lerp(p, 3.6F, 1.15F);
            drawAtlasBeam(vc, mat, 0, 0.08F, 0, Mth.lerp(p, 1.9F, 0.85F), 22.0F, time * 0.10F, rA, gA, bA, 0.58F * env);
            drawAtlasTiltedRing(vc, mat, 0, coreY, 0, cocoonR, 0.45F, -time * 0.13F, T_RUNE_RING, rA, gA, bA, 0.90F * env);
            drawAtlasTiltedRing(vc, mat, 0, coreY, 0, cocoonR * 0.88F, -0.58F, time * 0.15F, T_JUDGMENT_SEAL, rB, gB, bB, 0.86F * env);

            // 8 道裂隙符文光柱由外围 12.0F 螺旋收拢至 2.2F 奇点
            for (int i = 0; i < 8; i++) {
                float ang = i * (Mth.TWO_PI / 8.0F) - time * (0.06F + p * 0.08F);
                float rad = Mth.lerp(easeInOutCubic(p), 12.0F, 2.2F);
                float px = Mth.cos(ang) * rad;
                float pz = Mth.sin(ang) * rad;
                boolean alt = (i % 2 == 0);
                drawAtlasBeam(vc, mat, px, 0.08F, pz, 0.28F, 7.5F * env + 1.5F, time * 0.14F,
                        alt ? rA : rB, alt ? gA : gB, alt ? bA : bB, 0.68F * env);
            }
        } else {
            // 第二幕：postSwitch 前 10t 折界奇点缝合爆裂 + 8 晶面星芒爆射
            if (p < 0.25F) {
                float sp = p / 0.25F;
                float sa = (1.0F - sp);
                drawAtlasGroundTile(vc, mat, 0, 0.16F, 0, Mth.lerp(easeOutCubic(sp), 1.0F, 8.8F), time * 0.08F,
                        T_JUDGMENT_SEAL, 1.0F, 0.96F, 0.86F, 0.96F * sa);
                drawAtlasBeam(vc, mat, 0, 0.08F, 0, Mth.lerp(sp, 0.65F, 2.6F), 28.0F, time * 0.18F,
                        1.0F, 0.98F, 0.92F, 0.92F * sa);
                for (int i = 0; i < 8; i++) {
                    float ang = i * (Mth.TWO_PI / 8.0F) + sp * 0.65F;
                    float cr = Mth.lerp(easeOutCubic(sp), 0.8F, 7.6F);
                    float cy = coreY + (i % 2 == 0 ? 1.1F : -0.6F) * sp;
                    drawAtlasCrystal(vc, mat, Mth.cos(ang) * cr, cy, Mth.sin(ang) * cr, 0.56F * (0.45F + 0.55F * sa),
                            time * 0.22F + i, rB, gB, bB, 0.95F * sa);
                }
            }

            // 第三幕：新界专属配色帷幕墙与双层符文波纹轰然横扫全场 (1.4F -> 31.0F)
            float waveR = Mth.lerp(easeOutCubic(p), 1.4F, 31.0F);
            float waveAlpha = (1.0F - p) * 0.92F;
            drawAtlasGroundTile(vc, mat, 0, 0.13F, 0, waveR, time * 0.025F, T_RUNE_RING, rA, gA, bA, waveAlpha * 0.84F);
            drawAtlasCurtainWall(vc, mat, 0, 0.10F, 0, waveR, 5.8F * (0.45F + 0.55F * waveAlpha),
                    curtainTile, time * 0.032F, rA, gA, bA, waveAlpha * 0.80F, 32);

            float cocoonR = Mth.lerp(easeOutCubic(p), 1.25F, 5.2F);
            drawAtlasBeam(vc, mat, 0, 0.08F, 0, 1.95F * (0.40F + env * 0.78F), 24.0F, time * 0.09F, rA, gA, bA, 0.64F * env);
            drawAtlasTiltedRing(vc, mat, 0, coreY, 0, cocoonR, 0.45F, time * 0.11F, T_RUNE_RING, rA, gA, bA, 0.92F * env);
            drawAtlasTiltedRing(vc, mat, 0, coreY, 0, cocoonR * 0.90F, -0.58F, -time * 0.13F, T_JUDGMENT_SEAL, rB, gB, bB, 0.88F * env);

            // 8 枚阶段色晶面符印沿新界外围螺旋升腾后平滑淡出
            for (int i = 0; i < 8; i++) {
                float ang = i * (Mth.TWO_PI / 8.0F) + time * 0.09F;
                float rad = 2.8F + p * 6.4F;
                float px = Mth.cos(ang) * rad;
                float pz = Mth.sin(ang) * rad;
                float cy = 0.65F + p * 5.8F + Mth.sin(time * 0.12F + i) * 0.35F;
                boolean alt = (i % 2 == 0);
                drawAtlasCrystal(vc, mat, px, cy, pz, 0.42F, time * 0.14F + i,
                        alt ? rA : rB, alt ? gA : gB, alt ? bA : bB, 0.82F * env);
            }
        }
        ps.popPose();
    }

    /**
     * V3.3 电影级 7 秒「逆仪放逐」3D 世界演出（彻底告别斑马警戒条！）：
     * 地面 3 层高精圣印大法阵 + 8 座 3D 符文锚桩 + 8 道 90° 互锁镂空锻造锁链
     * + 2 道贴身枷锁环 + 高空封印圣轮与 4 道肩部辅链 + 透亮紫金符文吸扯光柱。
     */
    private void renderBanishRitual(OmniforgeRevenantEntity entity, float partialTick, float time,
                                    PoseStack ps, MultiBufferSource buf) {
        float t = entity.actionTick() + partialTick;
        float p = Mth.clamp(t / 140.0F, 0.0F, 1.0F);
        float liftY = (float) computeBanishLift(p);
        float bossCenterY = 1.85F + liftY;
        float tight = smoothstep(Mth.clamp(p / 0.88F, 0.0F, 1.0F));
        float implosion = t > 118.0F ? Mth.clamp((t - 118.0F) / 15.0F, 0.0F, 1.0F) : 0.0F;
        float shock = t > 133.0F ? Mth.clamp((t - 133.0F) / 7.0F, 0.0F, 1.0F) : 0.0F;
        float fadeIn = Mth.clamp(t / 10.0F, 0.0F, 1.0F);

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(ATLAS_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 1. 地面 3 层逆向旋转高精图集封印大法阵
        float r1 = 2.6F * (1.0F - implosion * 0.45F);
        float r2 = 4.6F * (1.0F - implosion * 0.35F);
        float r3 = 6.8F * (1.0F - implosion * 0.20F);
        drawAtlasGroundTile(vc, mat, 0, 0.07F, 0, r3, time * 0.018F, T_JUDGMENT_SEAL, 1.0F, 0.84F, 0.48F, 0.90F * fadeIn);
        drawAtlasGroundTile(vc, mat, 0, 0.09F, 0, r2, -time * 0.032F, T_RUNE_RING, 0.78F, 0.50F, 1.0F, 0.86F * fadeIn);
        drawAtlasGroundTile(vc, mat, 0, 0.11F, 0, r1, time * 0.055F, T_VOID_VORTEX, 0.82F, 0.46F, 1.0F, 0.88F * fadeIn);

        // 2. 透亮紫金符文流光吸扯光柱（118-133t 骤然收细蓄能，133-140t 双层爆开）
        float beamRad = Mth.lerp(implosion, 1.45F + 0.15F * Mth.sin(time * 0.25F), 0.36F);
        float coreRad = Mth.lerp(implosion, 0.60F, 0.18F);
        drawAtlasBeam(vc, mat, 0, 0.08F, 0, beamRad, 14.0F, time * 0.045F, 0.74F, 0.40F, 1.0F, 0.62F * fadeIn + implosion * 0.22F);
        drawAtlasBeam(vc, mat, 0, 0.08F, 0, coreRad, 14.5F, -time * 0.075F, 1.0F, 0.94F, 0.82F, 0.78F * fadeIn + implosion * 0.20F);
        if (shock > 0.001F) {
            float sr1 = Mth.lerp(shock, 1.2F, 12.0F);
            float sr2 = Mth.lerp(shock, 0.8F, 8.2F);
            drawAtlasGroundTile(vc, mat, 0, 0.15F, 0, sr1, time * 0.05F, T_RUNE_RING, 1.0F, 0.92F, 0.76F, 0.94F * (1.0F - shock));
            drawAtlasTiltedRing(vc, mat, 0, bossCenterY, 0, sr2, 0.18F, -time * 0.09F, T_JUDGMENT_SEAL, 0.92F, 0.68F, 1.0F, 0.90F * (1.0F - shock));
            drawAtlasBeam(vc, mat, 0, 0.08F, 0, Mth.lerp(shock, 0.6F, 4.0F), 18.5F, time * 0.12F, 1.0F, 0.95F, 0.85F, 0.78F * (1.0F - shock));
        }

        // 3. Boss 躯干周围 2 道贴身反向倾斜旋转的紫金枷锁环
        float shackleR = Mth.lerp(implosion, 1.95F, 0.55F);
        drawAtlasTiltedRing(vc, mat, 0, bossCenterY + 0.15F, 0, shackleR, 0.52F, time * 0.10F, T_JUDGMENT_SEAL, 1.0F, 0.86F, 0.48F, 0.92F * fadeIn);
        drawAtlasTiltedRing(vc, mat, 0, bossCenterY - 0.15F, 0, shackleR * 0.92F, -0.62F, -time * 0.13F, T_RUNE_RING, 0.84F, 0.54F, 1.0F, 0.88F * fadeIn);

        // 4. 高空 y=7.8 悬停巨型封印圣轮
        float sealY = 7.8F;
        float sealScale = 1.0F - implosion * 0.52F;
        drawAtlasGroundTile(vc, mat, 0, sealY, 0, 4.8F * sealScale, -time * 0.038F, T_JUDGMENT_SEAL, 1.0F, 0.86F, 0.48F, 0.94F * fadeIn);
        drawAtlasGroundTile(vc, mat, 0, sealY + 0.06F, 0, 3.4F * sealScale, time * 0.056F, T_RUNE_RING, 0.84F, 0.54F, 1.0F, 0.90F * fadeIn);

        // 5. 8 座 3D 符文锚桩 + 8 道 90° 交替互锁镂空锻造锁链直锁 Boss 躯干高度 bossCenterY
        float chainAnchorR = Mth.lerp(tight, 6.2F, 5.5F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + time * (0.006F + tight * 0.014F);
            float sx = Mth.cos(ang) * chainAnchorR;
            float sz = Mth.sin(ang) * chainAnchorR;
            drawAnchorPylon(vc, mat, sx, 0.06F, sz, 2.05F, time + i, 1.0F, 0.86F, 0.56F, fadeIn);
            float tx = Mth.cos(ang) * Mth.lerp(implosion, 0.88F, 0.14F);
            float tz = Mth.sin(ang) * Mth.lerp(implosion, 0.88F, 0.14F);
            drawForgedChain(vc, mat, sx, 1.90F, sz, tx, bossCenterY, tz,
                    0.28F + implosion * 0.04F, 0.88F, Mth.lerp(implosion, -0.22F, -0.02F), time, i,
                    1.0F, 0.94F, 0.84F, fadeIn);
            // 后段高空拉升 4 道辅链：从封印圣轮直锁 Boss 双肩
            if (p > 0.15F && i % 2 == 0) {
                float uAlpha = Mth.clamp((p - 0.15F) / 0.25F, 0.0F, 1.0F) * fadeIn;
                float ux = Mth.cos(ang + 0.39F) * (3.1F * sealScale);
                float uz = Mth.sin(ang + 0.39F) * (3.1F * sealScale);
                drawForgedChain(vc, mat, ux, sealY, uz, tx, bossCenterY + 0.45F, tz,
                        0.24F, 0.82F, Mth.lerp(implosion, 0.14F, 0.02F), -time * 1.1F, i + 4,
                        0.92F, 0.78F, 1.0F, uAlpha * 0.92F);
            }
        }
        ps.popPose();
    }

    private void renderAttackBursts(OmniforgeRevenantEntity entity, float partialTick, float time,
                                    PoseStack ps, MultiBufferSource buf) {
        BurstTracker tr = TRACKERS.get(entity.getId());
        if (tr == null || tr.burstAttack == null) return;
        float age = (entity.tickCount - tr.burstStartTick) + partialTick;
        if (age < 0.0F || age > BURST_DURATION) return;

        float bp = age / BURST_DURATION;
        OmniforgeAttackVfx.renderBurst(entity, tr.burstAttack, tr.burstAim, bp, time, ps, buf);
    }

    // =========================================================================
    // V3.3 图集原生 3D 原语（单面 4 顶点 emit，依赖 entityTranslucentEmissive NO_CULL 防 Z-fighting）
    // =========================================================================

    private static float tileU0(int tile) { return ((tile % 8) * 128) / 1024.0F + PAD_U; }
    private static float tileV0(int tile) { return ((tile / 8) * 128) / 512.0F + PAD_V; }
    private static float tileU1(int tile) { return (((tile % 8) + 1) * 128) / 1024.0F - PAD_U; }
    private static float tileV1(int tile) { return (((tile / 8) + 1) * 128) / 512.0F - PAD_V; }

    private static void emitUV(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                               float u, float v, float r, float g, float b, float a) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, Mth.clamp(a, 0.0F, 1.0F))
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static void drawAtlasGroundTile(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                            float halfSize, float rot, int tile,
                                            float r, float g, float b, float a) {
        float c = Mth.cos(rot), s = Mth.sin(rot);
        float dx = c * halfSize, dz = s * halfSize;
        float px = -s * halfSize, pz = c * halfSize;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        emitUV(vc, mat, cx - dx - px, cy, cz - dz - pz, u0, v0, r, g, b, a);
        emitUV(vc, mat, cx + dx - px, cy, cz + dz - pz, u1, v0, r, g, b, a);
        emitUV(vc, mat, cx + dx + px, cy, cz + dz + pz, u1, v1, r, g, b, a);
        emitUV(vc, mat, cx - dx + px, cy, cz - dz + pz, u0, v1, r, g, b, a);
    }

    private static void drawAtlasTiltedRing(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                            float halfSize, float tilt, float rot, int tile,
                                            float r, float g, float b, float a) {
        float c = Mth.cos(rot), s = Mth.sin(rot);
        float ct = Mth.cos(tilt), st = Mth.sin(tilt);
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        float[] sx = {-halfSize, halfSize, halfSize, -halfSize};
        float[] sz = {-halfSize, -halfSize, halfSize, halfSize};
        float[] wx = new float[4], wy = new float[4], wz = new float[4];
        for (int i = 0; i < 4; i++) {
            float rx = sx[i] * c - sz[i] * s;
            float rz = sx[i] * s + sz[i] * c;
            wx[i] = cx + rx;
            wy[i] = cy + rz * st;
            wz[i] = cz + rz * ct;
        }
        emitUV(vc, mat, wx[0], wy[0], wz[0], u0, v0, r, g, b, a);
        emitUV(vc, mat, wx[1], wy[1], wz[1], u1, v0, r, g, b, a);
        emitUV(vc, mat, wx[2], wy[2], wz[2], u1, v1, r, g, b, a);
        emitUV(vc, mat, wx[3], wy[3], wz[3], u0, v1, r, g, b, a);
    }

    private static void drawAtlasBeam(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                      float radius, float height, float rot,
                                      float r, float g, float b, float alpha) {
        float topY = baseY + height;
        float u0 = tileU0(T_RUNE_BEAM), v0 = tileV0(T_RUNE_BEAM), u1 = tileU1(T_RUNE_BEAM), v1 = tileV1(T_RUNE_BEAM);
        int sides = 6;
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * (Mth.TWO_PI / sides);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / sides);
            emitUV(vc, mat, cx + Mth.cos(a0) * radius, baseY, cz + Mth.sin(a0) * radius, u0, v1, r, g, b, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * radius, baseY, cz + Mth.sin(a1) * radius, u1, v1, r, g, b, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * radius, topY, cz + Mth.sin(a1) * radius, u1, v0, r, g, b, alpha * 0.72F);
            emitUV(vc, mat, cx + Mth.cos(a0) * radius, topY, cz + Mth.sin(a0) * radius, u0, v0, r, g, b, alpha * 0.72F);
        }
    }

    private static void drawAtlasCurtainWall(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                             float radius, float height, int tile, float scrollU,
                                             float r, float g, float b, float alpha, int segs) {
        float topY = baseY + height;
        float u0 = tileU0(tile), v0 = tileV0(tile), u1 = tileU1(tile), v1 = tileV1(tile);
        int useSegs = Math.max(24, segs);
        for (int i = 0; i < useSegs; i++) {
            float a0 = (i / (float) useSegs) * Mth.TWO_PI + scrollU;
            float a1 = ((i + 1) / (float) useSegs) * Mth.TWO_PI + scrollU;
            float su0 = (i % 2 == 0) ? u0 : u1;
            float su1 = (i % 2 == 0) ? u1 : u0;
            emitUV(vc, mat, cx + Mth.cos(a0) * radius, baseY, cz + Mth.sin(a0) * radius, su0, v1, r, g, b, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * radius, baseY, cz + Mth.sin(a1) * radius, su1, v1, r, g, b, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * radius, topY, cz + Mth.sin(a1) * radius, su1, v0, r, g, b, alpha);
            emitUV(vc, mat, cx + Mth.cos(a0) * radius, topY, cz + Mth.sin(a0) * radius, su0, v0, r, g, b, alpha);
        }
    }

    private static void drawAtlasCrystal(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                         float radius, float rot, float r, float g, float b, float a) {
        float[] bx = new float[4], bz = new float[4];
        for (int i = 0; i < 4; i++) {
            float ang = rot + i * (Mth.PI * 0.5F);
            bx[i] = cx + Mth.cos(ang) * radius;
            bz[i] = cz + Mth.sin(ang) * radius;
        }
        float topY = cy + radius * 1.4F;
        float botY = cy - radius * 1.4F;
        float u0 = tileU0(T_CRYSTAL_FACET), v0 = tileV0(T_CRYSTAL_FACET);
        float u1 = tileU1(T_CRYSTAL_FACET), v1 = tileV1(T_CRYSTAL_FACET);
        float um = (u0 + u1) * 0.5F;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float sh = (i % 2 == 0) ? 1.0F : 0.78F;
            emitUV(vc, mat, bx[i], cy, bz[i], u0, v1, r * sh, g * sh, b * sh, a);
            emitUV(vc, mat, bx[j], cy, bz[j], u1, v1, r * sh, g * sh, b * sh, a);
            emitUV(vc, mat, cx, topY, cz, um, v0, r * sh, g * sh, b * sh, a);
            emitUV(vc, mat, cx, topY, cz, um, v0, r * sh, g * sh, b * sh, a);
            emitUV(vc, mat, bx[i], cy, bz[i], u0, v0, r * sh * 0.78F, g * sh * 0.78F, b * sh * 0.78F, a);
            emitUV(vc, mat, bx[j], cy, bz[j], u1, v0, r * sh * 0.78F, g * sh * 0.78F, b * sh * 0.78F, a);
            emitUV(vc, mat, cx, botY, cz, um, v1, r * sh * 0.78F, g * sh * 0.78F, b * sh * 0.78F, a);
            emitUV(vc, mat, cx, botY, cz, um, v1, r * sh * 0.78F, g * sh * 0.78F, b * sh * 0.78F, a);
        }
    }

    /** 3D 符文锁魂锚桩（4 面削顶桩体 + 旋转基阵 + 顶部锚晶）。 */
    private static void drawAnchorPylon(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                        float height, float time, float r, float g, float b, float alpha) {
        drawAtlasGroundTile(vc, mat, cx, baseY + 0.02F, cz, 0.92F, time * 0.05F, T_RUNE_RING, r, g, b, alpha * 0.78F);
        float wBot = 0.34F, wTop = 0.22F;
        float u0 = tileU0(T_ANCHOR_PYLON), v0 = tileV0(T_ANCHOR_PYLON);
        float u1 = tileU1(T_ANCHOR_PYLON), v1 = tileV1(T_ANCHOR_PYLON);
        float[] angs = {0.0F, Mth.PI * 0.5F, Mth.PI, Mth.PI * 1.5F};
        for (int i = 0; i < 4; i++) {
            float a0 = angs[i] + 0.785F;
            float a1 = angs[(i + 1) % 4] + 0.785F;
            float sh = (i % 2 == 0) ? 1.0F : 0.78F;
            emitUV(vc, mat, cx + Mth.cos(a0) * wBot, baseY, cz + Mth.sin(a0) * wBot, u0, v1, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * wBot, baseY, cz + Mth.sin(a1) * wBot, u1, v1, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, cx + Mth.cos(a1) * wTop, baseY + height, cz + Mth.sin(a1) * wTop, u1, v0, r * sh, g * sh, b * sh, alpha);
            emitUV(vc, mat, cx + Mth.cos(a0) * wTop, baseY + height, cz + Mth.sin(a0) * wTop, u0, v0, r * sh, g * sh, b * sh, alpha);
        }
        drawAtlasCrystal(vc, mat, cx, baseY + height + 0.28F, cz, 0.24F, time * 0.14F, r, g, b, alpha);
    }

    /**
     * V3.3 360° 无死角双正交交错 3D 镂空锻造符文锁链（两道 90° 正交且相位错开半节的连续单面链带）。
     */
    private static void drawForgedChain(VertexConsumer vc, Matrix4f mat,
                                        float x0, float y0, float z0, float x1, float y1, float z1,
                                        float halfW, float linkLen, float arcY, float time, int seed,
                                        float r, float g, float b, float alphaScale) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float dist = Math.max(0.1F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        float ux = dx / dist, uy = dy / dist, uz = dz / dist;
        // 构造正交双翼向量（s1, s2），A/B 双带严格正交 90° 且零共面 Z-fighting
        float rx = -uz, rz = ux;
        float rLen = Mth.sqrt(rx * rx + rz * rz);
        float s1x, s1y, s1z;
        if (rLen < 0.001F) {
            s1x = 1.0F; s1y = 0.0F; s1z = 0.0F;
        } else {
            s1x = rx / rLen; s1y = 0.0F; s1z = rz / rLen;
        }
        float s2x = uy * s1z - uz * s1y;
        float s2y = uz * s1x - ux * s1z;
        float s2z = ux * s1y - uy * s1x;

        int links = Math.max(3, Math.round(dist / Math.max(0.45F, linkLen)));
        float u0 = tileU0(T_FORGED_CHAIN), v0 = tileV0(T_FORGED_CHAIN);
        float u1 = tileU1(T_FORGED_CHAIN), v1 = tileV1(T_FORGED_CHAIN);

        // A 带（法翼 s1，完整链节 0..links-1）
        float wx1 = s1x * halfW, wy1 = s1y * halfW, wz1 = s1z * halfW;
        for (int k = 0; k < links; k++) {
            float t0 = k / (float) links;
            float t1 = (k + 1) / (float) links;
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1) + Mth.sin(t0 * Mth.PI) * arcY, az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1) + Mth.sin(t1 * Mth.PI) * arcY, bz = Mth.lerp(t1, z0, z1);
            float pulse = 0.84F + 0.16F * Mth.sin(t0 * 9.0F - time * 0.28F + seed);
            float cr = Math.min(1.0F, r * pulse), cg = Math.min(1.0F, g * pulse), cb = Math.min(1.0F, b * pulse);
            emitUV(vc, mat, ax - wx1, ay - wy1, az - wz1, u0, v0, cr, cg, cb, alphaScale);
            emitUV(vc, mat, ax + wx1, ay + wy1, az + wz1, u1, v0, cr, cg, cb, alphaScale);
            emitUV(vc, mat, bx + wx1, by + wy1, bz + wz1, u1, v1, cr, cg, cb, alphaScale);
            emitUV(vc, mat, bx - wx1, by - wy1, bz - wz1, u0, v1, cr, cg, cb, alphaScale);
        }

        // B 带（法翼 s2，与 A 带正交 90° 且相位错开 +0.5 节，端头按比例精确裁切 UV）
        float wx2 = s2x * halfW, wy2 = s2y * halfW, wz2 = s2z * halfW;
        for (int k = 0; k <= links; k++) {
            float raw0 = (k - 0.5F) / (float) links;
            float raw1 = (k + 0.5F) / (float) links;
            float t0 = Math.max(0.0F, raw0);
            float t1 = Math.min(1.0F, raw1);
            if (t1 <= t0 + 1.0E-4F) continue;
            float vA = Mth.lerp((t0 - raw0) / (raw1 - raw0), v0, v1);
            float vB = Mth.lerp((t1 - raw0) / (raw1 - raw0), v0, v1);
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1) + Mth.sin(t0 * Mth.PI) * arcY, az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1) + Mth.sin(t1 * Mth.PI) * arcY, bz = Mth.lerp(t1, z0, z1);
            float pulse = 0.80F + 0.20F * Mth.sin(t0 * 9.0F - time * 0.28F + seed + 1.57F);
            float cr = Math.min(1.0F, r * pulse), cg = Math.min(1.0F, g * pulse), cb = Math.min(1.0F, b * pulse);
            emitUV(vc, mat, ax - wx2, ay - wy2, az - wz2, u0, vA, cr, cg, cb, alphaScale);
            emitUV(vc, mat, ax + wx2, ay + wy2, az + wz2, u1, vA, cr, cg, cb, alphaScale);
            emitUV(vc, mat, bx + wx2, by + wy2, bz + wz2, u1, vB, cr, cg, cb, alphaScale);
            emitUV(vc, mat, bx - wx2, by - wy2, bz - wz2, u0, vB, cr, cg, cb, alphaScale);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(OmniforgeRevenantEntity entity) {
        return BASE_TEX;
    }
}
