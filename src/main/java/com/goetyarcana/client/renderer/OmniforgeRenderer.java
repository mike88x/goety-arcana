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
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    private static final int RING_SEGS = 44;
    private static final int PRISM_SIDES = 8;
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

        if (state == OmniforgeRevenantEntity.INTRO) {
            renderIntroRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.TRANSITION) {
            renderTransitionRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.BANISHING) {
            renderBanishRitual(entity, partialTick, time, ps, buf);
        } else if (state == OmniforgeRevenantEntity.COMBAT) {
            OmniforgeAttack atk = entity.attack();
            if (atk != null) {
                renderTelegraphZones(entity, atk, partialTick, time, ps, buf);
            }
        }

        // 招式结算后的立体爆发光柱与扩散冲击波
        renderAttackBursts(entity, partialTick, time, ps, buf);

        // 共鸣光柱：立体旋转八棱奥术光束 + 底部接引环 + 上升光环
        Optional<BlockPos> colOpt = entity.column();
        if (colOpt.isPresent()) {
            renderResonanceColumn(entity, colOpt.get(), partialTick, time, ps, buf);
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
     * 庞大开场仪式（两档兼容旧 60t / 新 160t）：
     * 3 层逆转巨型法阵（外环 14.0F）+ 26 格高双层八棱聚能光柱 + 8 道外围仪式能量光缆 + 28 格苍月威压冲击波。
     */
    private void renderIntroRitual(OmniforgeRevenantEntity entity, float partialTick, float time,
                                   PoseStack ps, MultiBufferSource buf) {
        float t = entity.actionTick() + partialTick;
        float openP = smoothstep(Mth.clamp(t / 40.0F, 0.0F, 1.0F));
        float tailFade = t > 142.0F ? Mth.clamp(1.0F - (t - 142.0F) / 18.0F, 0.0F, 1.0F) : 1.0F;
        float fade = Mth.clamp(t / 10.0F, 0.0F, 1.0F) * tailFade;
        float introLift = (float) computeIntroLift(t);
        float coreY = 2.6F + introLift;

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 1. 3 层逆转巨型星渊召唤法阵（最大外环半径 14.0F）
        float rOuter = Mth.lerp(openP, 2.2F, 14.0F);
        float rMid = Mth.lerp(openP, 1.5F, 9.2F);
        float rIn = Mth.lerp(openP, 0.9F, 4.4F);
        drawRing(vc, mat, 0, 0.08F, 0, Math.max(0.2F, rOuter - 0.34F), rOuter, 0.56F, 0.88F, 1.0F, 0.78F * fade);
        drawRing(vc, mat, 0, 0.10F, 0, Math.max(0.2F, rMid - 0.26F), rMid, 0.76F, 0.52F, 1.0F, 0.70F * fade);
        drawRing(vc, mat, 0, 0.12F, 0, Math.max(0.2F, rIn - 0.22F), rIn, 0.90F, 0.97F, 1.0F, 0.82F * fade);
        drawSpokes(vc, mat, 0, 0.11F, 0, rIn, rOuter, 8, 0.16F, time * 0.022F, 0.68F, 0.92F, 1.0F, 0.58F * fade);
        drawSpokes(vc, mat, 0, 0.12F, 0, rIn * 0.6F, rMid, 8, 0.12F, -time * 0.036F, 0.84F, 0.62F, 1.0F, 0.54F * fade);

        // 2. 26 格高双层八棱聚能光柱
        float beamFocus = t > 118.0F ? Mth.clamp((t - 118.0F) / 22.0F, 0.0F, 1.0F) : 0.0F;
        float beamOuterR = Mth.lerp(openP, 0.8F, 2.35F) * (1.0F - beamFocus * 0.35F);
        float beamCoreR = Mth.lerp(openP, 0.3F, 0.92F) * (1.0F + beamFocus * 0.25F);
        drawPrismBeam(vc, mat, 0, 0.08F, 0, beamOuterR, 26.0F, time * 0.045F, 0.52F, 0.86F, 1.0F, 0.30F * fade);
        drawPrismBeam(vc, mat, 0, 0.08F, 0, beamCoreR, 26.0F, -time * 0.085F, 0.92F, 0.98F, 1.0F, 0.48F * fade);

        // 3. 8 道外围仪式能量光缆：舞台外沿 (r=13.0F, y=0.25F) 直连 Boss 高空凝核
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + time * 0.014F;
            float sx = Mth.cos(ang) * 13.0F;
            float sz = Mth.sin(ang) * 13.0F;
            float tx = Mth.cos(ang) * 0.65F;
            float tz = Mth.sin(ang) * 0.65F;
            boolean cyan = (i % 2 == 0);
            drawEnergyCable(vc, mat, sx, 0.25F, sz, tx, coreY, tz, 0.14F, 10, time, i,
                    cyan ? 0.56F : 0.82F, cyan ? 0.90F : 0.52F, 1.0F, 0.82F * fade * openP);
        }

        // 4. 苍月威压横扫冲击波（兼容 48..60t 旧后端与 118..156t 新后端高潮）
        float waveP = -1.0F;
        if (t >= 118.0F && t <= 156.0F) {
            waveP = (t - 118.0F) / 38.0F;
        } else if (t >= 48.0F && t <= 60.0F) {
            waveP = (t - 48.0F) / 12.0F;
        }
        if (waveP >= 0.0F) {
            float wr = Mth.lerp(easeOutCubic(waveP), 1.6F, 28.0F);
            float wa = (1.0F - waveP) * 0.90F;
            drawRing(vc, mat, 0, 0.18F, 0, Math.max(0.2F, wr - 0.85F), wr, 0.82F, 0.96F, 1.0F, wa);
            drawCylinderWall(vc, mat, 0, 0.12F, 0, wr, 2.8F * (1.0F - waveP * 0.5F), 0.66F, 0.90F, 1.0F, wa * 0.52F);
        }
        ps.popPose();
    }

    /**
     * 真无缝两段式变身过场：Boss 周围双层交叉 3D 光茧圣环 + 8 道螺旋能量柱 + 30 格全场空间重构波纹光墙。
     */
    private void renderTransitionRitual(OmniforgeRevenantEntity entity, float partialTick, float time,
                                        PoseStack ps, MultiBufferSource buf) {
        TransitionTracker tt = updateTransitionTracker(entity, time);
        boolean preSwitch = (entity.phase() == tt.lastCombatPhase);
        float p = preSwitch
                ? Mth.clamp((time - tt.preStartAge) / 45.0F, 0.0F, 1.0F)
                : Mth.clamp((time - tt.postStartAge) / 45.0F, 0.0F, 1.0F);
        float env = preSwitch ? (0.35F + 0.65F * p) : (1.0F - smoothstep(p));
        int phase = entity.phase();
        float rA = 0.46F, gA = 0.88F, bA = 1.0F;
        float rB = 1.0F, gB = 0.52F, bB = 0.24F;
        if (phase >= 8) {
            rA = 0.92F; gA = 0.22F; bA = 0.42F;
            rB = 1.0F; gB = 0.82F; bB = 0.38F;
        } else if (phase < 4) {
            rA = 0.66F; gA = 0.38F; bA = 1.0F;
            rB = 0.42F; gB = 0.94F; bB = 0.72F;
        }

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 1. 全场 3D 空间重构波纹光墙（1.5F -> 30.0F 横扫整个 65x65 舞台）
        float waveR = Mth.lerp(easeOutCubic(p), 1.5F, 30.0F);
        float waveAlpha = (preSwitch ? Mth.sin(p * (float) Math.PI) : (1.0F - p)) * 0.86F;
        drawRing(vc, mat, 0, 0.14F, 0, Math.max(0.2F, waveR - 0.85F), waveR, rA, gA, bA, waveAlpha);
        drawRing(vc, mat, 0, 0.18F, 0, Math.max(0.2F, waveR * 0.74F - 0.35F), waveR * 0.74F, rB, gB, bB, waveAlpha * 0.78F);
        drawCylinderWall(vc, mat, 0, 0.10F, 0, waveR, 5.2F * (0.45F + 0.55F * waveAlpha), rA, gA, bA, waveAlpha * 0.46F);
        drawCylinderWall(vc, mat, 0, 0.10F, 0, waveR + 0.35F, 2.2F, rB, gB, bB, waveAlpha * 0.62F);

        // 2. Boss 周围双层交叉 3D 光茧圣环 + 贯通光柱
        float liftY = preSwitch ? smoothstep(p) * 1.65F : (1.0F - smoothstep(Mth.clamp(p / 0.85F, 0.0F, 1.0F))) * 1.65F;
        float coreY = 1.9F + liftY;
        float cocoonR = preSwitch ? Mth.lerp(p, 3.0F, 1.25F) : Mth.lerp(easeOutCubic(p), 1.25F, 4.4F);
        drawPrismBeam(vc, mat, 0, 0.08F, 0, 1.75F * (0.45F + env * 0.75F), 22.0F, time * 0.09F, rA, gA, bA, 0.38F * env);
        drawRing(vc, mat, 0, coreY - 0.6F, 0, Math.max(0.2F, cocoonR - 0.24F), cocoonR, rA, gA, bA, 0.85F * env);
        drawRing(vc, mat, 0, coreY + 0.6F, 0, Math.max(0.2F, cocoonR * 0.85F - 0.20F), cocoonR * 0.85F, rB, gB, bB, 0.80F * env);
        drawSpokes(vc, mat, 0, coreY, 0, 0.4F, cocoonR + 0.6F, 6, 0.12F, time * 0.12F, 1.0F, 0.94F, 0.82F, 0.68F * env);

        // 3. 8 道螺旋上升裂变能量柱
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + time * 0.09F;
            float rad = 2.4F + p * 4.4F;
            float px = Mth.cos(ang) * rad;
            float pz = Mth.sin(ang) * rad;
            boolean alt = (i % 2 == 0);
            drawPrismBeam(vc, mat, px, 0.08F, pz, 0.24F, 8.5F * env + 1.8F, -time * 0.14F,
                    alt ? rA : rB, alt ? gA : gB, alt ? bA : bB, 0.58F * env);
        }
        ps.popPose();
    }

    /**
     * 电影级 7 秒「逆仪放逐」3D 世界演出：
     * 地面 3 层逆转紫金大法阵 + 贯通天地八棱吸扯光柱 + 高空双层封印圣环 + 8 道实时紧咬 Boss 躯干的密实锁链带。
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

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();

        // 1. 地面 3 层逆向旋转紫金大法阵 + 8 根径向符光束
        float r1 = 2.4F * (1.0F - implosion * 0.45F);
        float r2 = 4.6F * (1.0F - implosion * 0.35F);
        float r3 = 6.6F * (1.0F - implosion * 0.20F);
        drawRing(vc, mat, 0, 0.07F, 0, Math.max(0.2F, r1 - 0.18F), r1, 1.0F, 0.82F, 0.38F, 0.86F * fadeIn);
        drawRing(vc, mat, 0, 0.08F, 0, Math.max(0.2F, r2 - 0.22F), r2, 0.72F, 0.36F, 1.0F, 0.80F * fadeIn);
        drawRing(vc, mat, 0, 0.09F, 0, Math.max(0.2F, r3 - 0.28F), r3, 1.0F, 0.80F, 0.42F, 0.90F * fadeIn);
        drawRing(vc, mat, 0, 0.06F, 0, 0.0F, r1, 0.56F, 0.24F, 0.84F, 0.26F * fadeIn);
        drawSpokes(vc, mat, 0, 0.10F, 0, r1, r3, 8, 0.14F, time * 0.025F, 1.0F, 0.86F, 0.52F, 0.65F * fadeIn);
        drawSpokes(vc, mat, 0, 0.11F, 0, r1, r2, 8, 0.10F, -time * 0.042F, 0.76F, 0.46F, 1.0F, 0.62F * fadeIn);

        // 2. 贯通天地的八棱星渊吸扯光柱（118-133t 骤然收细蓄能，133-140t 双层爆开）
        float beamRad = Mth.lerp(implosion, 1.35F + 0.15F * Mth.sin(time * 0.25F), 0.32F);
        float coreRad = Mth.lerp(implosion, 0.55F, 0.16F);
        drawPrismBeam(vc, mat, 0, 0.08F, 0, beamRad, 13.0F, time * 0.045F, 0.68F, 0.34F, 0.98F, 0.30F * fadeIn + implosion * 0.22F);
        drawPrismBeam(vc, mat, 0, 0.08F, 0, coreRad, 13.5F, -time * 0.075F, 1.0F, 0.92F, 0.78F, 0.46F * fadeIn + implosion * 0.36F);
        if (shock > 0.001F) {
            float sr1 = Mth.lerp(shock, 0.8F, 11.5F);
            float sr2 = Mth.lerp(shock, 0.4F, 7.8F);
            drawRing(vc, mat, 0, 0.16F, 0, Math.max(0.1F, sr1 - 0.65F), sr1, 1.0F, 0.92F, 0.74F, 0.92F * (1.0F - shock));
            drawRing(vc, mat, 0, bossCenterY, 0, Math.max(0.1F, sr2 - 0.55F), sr2, 0.86F, 0.58F, 1.0F, 0.88F * (1.0F - shock));
            drawPrismBeam(vc, mat, 0, 0.08F, 0, Mth.lerp(shock, 0.5F, 3.8F), 18.0F, time * 0.12F, 1.0F, 0.95F, 0.85F, 0.68F * (1.0F - shock));
        }

        // 3. 高空 y=7.8 悬停大型双层逆转封印圣环 + 8 枚放射刻度齿
        float sealY = 7.8F;
        float sealScale = 1.0F - implosion * 0.55F;
        float srIn = 3.2F * sealScale;
        float srOut = 4.5F * sealScale;
        drawRing(vc, mat, 0, sealY, 0, Math.max(0.2F, srIn - 0.24F), srIn, 0.84F, 0.52F, 1.0F, 0.88F * fadeIn);
        drawRing(vc, mat, 0, sealY + 0.08F, 0, Math.max(0.2F, srOut - 0.28F), srOut, 1.0F, 0.82F, 0.40F, 0.92F * fadeIn);
        drawSpokes(vc, mat, 0, sealY + 0.04F, 0, srIn, srOut + 0.85F * sealScale, 8, 0.18F, -time * 0.055F, 1.0F, 0.86F, 0.50F, 0.85F * fadeIn);

        // 4. 8 道密实紫金封印锁链带：地面 r=6.2 直连 Boss 实时躯干中心高度 bossCenterY（零空气脱节！）
        float chainAnchorR = Mth.lerp(tight, 6.2F, 5.4F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + time * (0.008F + tight * 0.02F);
            float sx = Mth.cos(ang) * chainAnchorR;
            float sz = Mth.sin(ang) * chainAnchorR;
            float tx = Mth.cos(ang) * Mth.lerp(implosion, 0.85F, 0.12F);
            float tz = Mth.sin(ang) * Mth.lerp(implosion, 0.85F, 0.12F);
            drawChainBand(vc, mat, sx, 0.18F, sz, tx, bossCenterY, tz,
                    0.16F + implosion * 0.06F, 12, time, i, fadeIn);
            // 后段高空拉升辅链：从圣环直连 Boss 躯干
            if (p > 0.15F) {
                float uAlpha = Mth.clamp((p - 0.15F) / 0.25F, 0.0F, 1.0F) * fadeIn;
                float ux = Mth.cos(ang + 0.39F) * srIn;
                float uz = Mth.sin(ang + 0.39F) * srIn;
                drawChainBand(vc, mat, ux, sealY, uz, tx, bossCenterY + 0.45F, tz,
                        0.12F, 10, -time * 1.1F, i + 4, uAlpha * 0.88F);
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
        float fade = (1.0F - bp) * (1.0F - bp);
        OmniforgeAttack atk = tr.burstAttack;
        int rgb = atk.color;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        List<OmniforgeAttack.Zone> zones = atk.zones(tr.burstAim, atk.duration());
        for (OmniforgeAttack.Zone zone : zones) {
            Vec3 c = zone.center();
            float cx = (float) (c.x - ex);
            float cy = (float) (c.y - ey + 0.08D);
            float cz = (float) (c.z - ez);
            float outer = (float) zone.outer();
            float waveR = Mth.lerp(bp, Math.max(0.4F, outer * 0.6F), outer + (atk.heavy ? 2.4F : 1.1F));
            drawRing(vc, mat, cx, cy, cz, Math.max(0.1F, waveR - 0.35F), waveR, 1.0F, 0.96F, 0.86F, 0.82F * fade);
            if (atk.heavy) {
                float pRad = Math.max(0.25F, outer * 0.34F * (1.0F - bp * 0.45F));
                drawPrismBeam(vc, mat, cx, cy, cz, pRad, 14.0F * (0.45F + 0.55F * (1.0F - bp * 0.3F)),
                        time * 0.12F, r, g, b, 0.48F * fade);
                drawPrismBeam(vc, mat, cx, cy, cz, pRad * 0.46F, 14.5F,
                        -time * 0.16F, 1.0F, 0.96F, 0.88F, 0.64F * fade);
                float waveR2 = Mth.lerp(bp, 0.4F, outer + 3.6F);
                drawRing(vc, mat, cx, cy + 0.18F, cz, Math.max(0.1F, waveR2 - 0.25F), waveR2, r, g, b, 0.72F * fade);
            } else {
                float pRad = Math.max(0.18F, outer * 0.26F * (1.0F - bp * 0.5F));
                drawPrismBeam(vc, mat, cx, cy, cz, pRad, 2.6F * (1.0F - bp * 0.35F), time * 0.10F, r, g, b, 0.52F * fade);
            }
        }
        ps.popPose();
    }

    private void renderResonanceColumn(OmniforgeRevenantEntity entity, BlockPos colPos,
                                       float partialTick, float time, PoseStack ps, MultiBufferSource buf) {
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        Vec3 p = Vec3.atBottomCenterOf(colPos);
        float cx = (float) (p.x - ex);
        float cy = (float) (p.y - ey + 0.08D);
        float cz = (float) (p.z - ez);

        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        // 12 格高旋转八棱奥术棱柱光束 + 白金内芯
        drawPrismBeam(vc, mat, cx, cy, cz, 0.56F + Mth.sin(time * 0.14F) * 0.05F, 12.0F, time * 0.05F, 1.0F, 0.84F, 0.36F, 0.32F);
        drawPrismBeam(vc, mat, cx, cy, cz, 0.24F, 12.5F, -time * 0.09F, 1.0F, 0.98F, 0.84F, 0.62F);
        // 底部双层旋转接引圆环
        drawRing(vc, mat, cx, cy, cz, 1.18F, 1.38F, 1.0F, 0.86F, 0.42F, 0.88F);
        drawRing(vc, mat, cx, cy + 0.03F, cz, 1.55F, 1.70F, 0.82F, 0.95F, 1.0F, 0.62F);
        drawSpokes(vc, mat, cx, cy + 0.02F, cz, 0.55F, 1.65F, 6, 0.09F, time * 0.06F, 1.0F, 0.90F, 0.54F, 0.72F);
        // 3 圈匀速上升光环
        for (int k = 0; k < 3; k++) {
            float rp = ((time * 0.028F) + k / 3.0F) % 1.0F;
            float ry = cy + rp * 9.0F;
            float rr = Mth.lerp(rp, 1.10F, 0.52F);
            float ra = Mth.sin(rp * (float) Math.PI) * 0.82F;
            drawRing(vc, mat, cx, ry, cz, Math.max(0.1F, rr - 0.10F), rr, 1.0F, 0.95F, 0.72F, ra);
        }
        ps.popPose();
    }

    private void renderTelegraphZones(OmniforgeRevenantEntity entity, OmniforgeAttack atk,
                                      float partialTick, float time, PoseStack ps, MultiBufferSource buf) {
        float progress = Mth.clamp((entity.actionTick() + partialTick) / (float) Math.max(1, atk.windup), 0.0F, 1.0F);
        int rgb = atk.color;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        boolean flash = atk.heavy && (atk.windup - entity.actionTick()) <= 6 && (entity.actionTick() % 2 == 0);
        if (flash) {
            r = 1.0F;
            g = 0.95F;
            b = 0.76F;
        }

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        for (OmniforgeAttack.Zone zone : atk.zones(entity.aim(), entity.actionTick() - atk.windup)) {
            Vec3 c = zone.center();
            float cx = (float) (c.x - ex);
            float cy = (float) (c.y - ey + 0.075D);
            float cz = (float) (c.z - ez);
            float outer = (float) zone.outer();
            float inner = (float) zone.inner();

            // 淡底危险区 + 高亮外警告环
            drawRing(vc, mat, cx, cy - 0.005F, cz, inner, outer, r, g, b, (atk.heavy ? 0.16F : 0.10F) + (flash ? 0.16F : 0.0F));
            drawRing(vc, mat, cx, cy, cz, Math.max(0.1F, outer - 0.18F), outer, r, g, b, flash ? 0.96F : 0.82F);
            // 内安全圈环（ECLIPSE / POLAR_RING）
            if (inner > 0.15F) {
                drawRing(vc, mat, cx, cy, cz, inner, inner + 0.18F, r, g, b, 0.72F);
            }
            // 充能扩散提示环
            float fillR = Mth.lerp(progress, inner, outer);
            drawRing(vc, mat, cx, cy + 0.005F, cz, Math.max(inner, fillR - 0.24F), fillR, 1.0F, 0.95F, 0.82F,
                    (atk.heavy ? 0.48F : 0.34F) + progress * 0.34F);
            if (atk.heavy) {
                drawSpokes(vc, mat, cx, cy + 0.008F, cz, Math.max(0.25F, inner), outer, 6, 0.08F, time * 0.03F, r, g, b, 0.42F);
            }
        }
        ps.popPose();
    }

    private static void drawPrismBeam(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                      float radius, float height, float rot,
                                      float r, float g, float b, float alpha) {
        float topY = baseY + height;
        for (int i = 0; i < PRISM_SIDES; i++) {
            float a0 = rot + i * (Mth.TWO_PI / PRISM_SIDES);
            float a1 = rot + (i + 1) * (Mth.TWO_PI / PRISM_SIDES);
            float x0 = cx + Mth.cos(a0) * radius;
            float z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius;
            float z1 = cz + Mth.sin(a1) * radius;
            float aTop = alpha * 0.18F;
            emitV(vc, mat, x0, baseY, z0, r, g, b, alpha);
            emitV(vc, mat, x1, baseY, z1, r, g, b, alpha);
            emitV(vc, mat, x1, topY, z1, r, g, b, aTop);
            emitV(vc, mat, x0, topY, z0, r, g, b, aTop);
        }
    }

    private static void drawSpokes(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                   float rIn, float rOut, int count, float halfW, float rot,
                                   float r, float g, float b, float alpha) {
        for (int i = 0; i < count; i++) {
            float ang = rot + i * (Mth.TWO_PI / count);
            float dx = Mth.cos(ang), dz = Mth.sin(ang);
            float px = -dz * halfW, pz = dx * halfW;
            emitV(vc, mat, cx + dx * rIn - px, cy, cz + dz * rIn - pz, r, g, b, alpha);
            emitV(vc, mat, cx + dx * rIn + px, cy, cz + dz * rIn + pz, r, g, b, alpha);
            emitV(vc, mat, cx + dx * rOut + px, cy, cz + dz * rOut + pz, r, g, b, alpha * 0.45F);
            emitV(vc, mat, cx + dx * rOut - px, cy, cz + dz * rOut - pz, r, g, b, alpha * 0.45F);
        }
    }

    /** 绘制连续交错的紫金实体宽带锁链，带周期性亮金锁环节 */
    private static void drawChainBand(VertexConsumer vc, Matrix4f mat,
                                      float x0, float y0, float z0, float x1, float y1, float z1,
                                      float width, int segs, float time, int seed, float alphaScale) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float horizLen = Math.max(0.001F, Mth.sqrt(dx * dx + dz * dz));
        float sx = -dz / horizLen * width;
        float sz = dx / horizLen * width;
        for (int k = 0; k < segs; k++) {
            float t0 = k / (float) segs;
            float t1 = (k + 1) / (float) segs;
            // 轻微受拉紧波纹
            float sag0 = Mth.sin(t0 * (float) Math.PI) * -0.18F;
            float sag1 = Mth.sin(t1 * (float) Math.PI) * -0.18F;
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1) + sag0, az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1) + sag1, bz = Mth.lerp(t1, z0, z1);
            boolean goldLink = ((k + seed + (int) (time * 0.25F)) % 2 == 0);
            float r = goldLink ? 1.0F : 0.72F;
            float g = goldLink ? 0.84F : 0.36F;
            float b = goldLink ? 0.40F : 1.0F;
            float a = (goldLink ? 0.94F : 0.76F) * alphaScale;
            // 横带
            emitV(vc, mat, ax - sx, ay, az - sz, r, g, b, a);
            emitV(vc, mat, ax + sx, ay, az + sz, r, g, b, a);
            emitV(vc, mat, bx + sx, by, bz + sz, r, g, b, a);
            emitV(vc, mat, bx - sx, by, bz - sz, r, g, b, a);
            // 正交竖带（让锁链从任何视角都立体饱满）
            float vy = width * 0.95F;
            emitV(vc, mat, ax, ay - vy, az, r, g, b, a * 0.9F);
            emitV(vc, mat, ax, ay + vy, az, r, g, b, a * 0.9F);
            emitV(vc, mat, bx, by + vy, bz, r, g, b, a * 0.9F);
            emitV(vc, mat, bx, by - vy, bz, r, g, b, a * 0.9F);
        }
    }

    /** 绘制 3D 仪式汇聚能量光缆（带流动脉冲高亮节）。 */
    private static void drawEnergyCable(VertexConsumer vc, Matrix4f mat,
                                        float x0, float y0, float z0, float x1, float y1, float z1,
                                        float width, int segs, float time, int seed,
                                        float cr, float cg, float cb, float alphaScale) {
        float dx = x1 - x0, dz = z1 - z0;
        float horizLen = Math.max(0.001F, Mth.sqrt(dx * dx + dz * dz));
        float sx = -dz / horizLen * width;
        float sz = dx / horizLen * width;
        for (int k = 0; k < segs; k++) {
            float t0 = k / (float) segs;
            float t1 = (k + 1) / (float) segs;
            float arc0 = Mth.sin(t0 * (float) Math.PI) * 1.45F;
            float arc1 = Mth.sin(t1 * (float) Math.PI) * 1.45F;
            float ax = Mth.lerp(t0, x0, x1), ay = Mth.lerp(t0, y0, y1) + arc0, az = Mth.lerp(t0, z0, z1);
            float bx = Mth.lerp(t1, x0, x1), by = Mth.lerp(t1, y0, y1) + arc1, bz = Mth.lerp(t1, z0, z1);
            float pulse = 0.55F + 0.45F * Mth.sin(t0 * 8.0F - time * 0.35F + seed);
            float a = Mth.clamp(alphaScale * pulse, 0.0F, 1.0F);
            emitV(vc, mat, ax - sx, ay, az - sz, cr, cg, cb, a);
            emitV(vc, mat, ax + sx, ay, az + sz, cr, cg, cb, a);
            emitV(vc, mat, bx + sx, by, bz + sz, cr, cg, cb, a);
            emitV(vc, mat, bx - sx, by, bz - sz, cr, cg, cb, a);
            float vy = width * 0.9F;
            emitV(vc, mat, ax, ay - vy, az, 1.0F, 0.97F, 0.90F, a * 0.72F);
            emitV(vc, mat, ax, ay + vy, az, 1.0F, 0.97F, 0.90F, a * 0.72F);
            emitV(vc, mat, bx, by + vy, bz, 1.0F, 0.97F, 0.90F, a * 0.72F);
            emitV(vc, mat, bx, by - vy, bz, 1.0F, 0.97F, 0.90F, a * 0.72F);
        }
    }

    /** 绘制全场立体圆柱发光波纹幕墙（底实顶虚，用于开场冲击波与无缝重构浪潮）。 */
    private static void drawCylinderWall(VertexConsumer vc, Matrix4f mat, float cx, float baseY, float cz,
                                         float radius, float height, float r, float g, float b, float alpha) {
        float topY = baseY + height;
        for (int i = 0; i < RING_SEGS; i++) {
            float a0 = (float) (i * (Math.PI * 2.0D / RING_SEGS));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0D / RING_SEGS));
            float x0 = cx + Mth.cos(a0) * radius;
            float z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius;
            float z1 = cz + Mth.sin(a1) * radius;
            emitV(vc, mat, x0, baseY, z0, r, g, b, alpha);
            emitV(vc, mat, x1, baseY, z1, r, g, b, alpha);
            emitV(vc, mat, x1, topY, z1, r, g, b, 0.0F);
            emitV(vc, mat, x0, topY, z0, r, g, b, 0.0F);
        }
    }

    private static void drawRing(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                 float rIn, float rOut, float r, float g, float b, float a) {
        for (int i = 0; i < RING_SEGS; i++) {
            float a0 = (float) (i * (Math.PI * 2.0D / RING_SEGS));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0D / RING_SEGS));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitV(vc, mat, cx + c0 * rIn, cy, cz + s0 * rIn, r, g, b, a);
            emitV(vc, mat, cx + c0 * rOut, cy, cz + s0 * rOut, r, g, b, a);
            emitV(vc, mat, cx + c1 * rOut, cy, cz + s1 * rOut, r, g, b, a);
            emitV(vc, mat, cx + c1 * rIn, cy, cz + s1 * rIn, r, g, b, a);
        }
    }

    private static void emitV(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                              float r, float g, float b, float a) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(0.5F, 0.5F)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(OmniforgeRevenantEntity entity) {
        return BASE_TEX;
    }
}
