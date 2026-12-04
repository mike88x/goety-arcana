package com.goetyarcana.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 群魂汲取（Soul Siphon）世界视觉特效总控（MC 1.20.1 / Forge 原生，零第三方库）：
 *
 * 1) 脚下精致主法阵（半径 3.6 格，256x256 高饱和贴图 + RenderType.eyes 加法自发光）：
 *    - 紧贴玩家脚下不穿模、不悬空，黑夜/红土上也能发出耀眼冰蓝灵魂辉光（绝不发灰）；
 * 2) 外圈 9.0 格贴地灵焰边界环：
 *    - 沿半径 9 格圆周自动探测地形高低并贴地升腾灵魂青灵尘，山坡/河谷也能自然起伏标明范围！
 * 3) spawnDrainStream(...)：
 *    - 在仰头怪物胸口与玩家掌心之间生成弯曲上扬后汇入的苍蓝魂流粒子链 + 目标锁魂印记。
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulSiphonFX {

    private static final ResourceLocation CIRCLE_TEX =
            new ResourceLocation("goetyarcana", "textures/effect/soul_siphon_circle.png");

    /** 脚下精致主法阵半径（3.6 格，紧贴玩家不穿模） */
    public static final float CORE_CIRCLE_RADIUS = 3.6F;
    /** 技能实际作用范围外边界半径（9.0 格，以贴地灵尘边环标示） */
    public static final float OUTER_BOUNDARY_RADIUS = 9.0F;

    private static final Map<Integer, CircleState> ACTIVE_CIRCLES = new HashMap<>();

    private SoulSiphonFX() {}

    /** 开启或刷新某玩家的冥域法阵与 9 格贴地边界环 */
    public static void startCircle(int casterId, int durationTicks) {
        startCircle(casterId, durationTicks, null);
    }

    /**
     * 开启或保活刷新某玩家的冥域法阵与 9 格贴地边界环（支持每 tick 重复调用，不会重置展开进度 age）。
     * @param casterId 施法玩家 entityId
     * @param remainTicks 剩余引导时长（tick）
     * @param boundaryParticle 9 格贴地边界环粒子（传 null 自动用 SOUL_FIRE_FLAME）
     */
    public static void startCircle(int casterId, int remainTicks, @Nullable ParticleOptions boundaryParticle) {
        int safeRemain = Math.max(1, remainTicks);
        CircleState existing = ACTIVE_CIRCLES.get(casterId);
        if (existing != null) {
            // 已存在法阵：只刷新剩余寿命，绝不重置 age，避免每 tick 调用时卡在展开第 1 帧！
            existing.durationTicks = Math.max(existing.durationTicks, existing.age + safeRemain);
            if (boundaryParticle != null) {
                existing.boundaryParticle = boundaryParticle;
            }
            return;
        }
        ACTIVE_CIRCLES.put(casterId, new CircleState(
                safeRemain,
                CORE_CIRCLE_RADIUS,
                OUTER_BOUNDARY_RADIUS,
                boundaryParticle != null ? boundaryParticle : ParticleTypes.SOUL_FIRE_FLAME
        ));
    }

    /** 提前中断引导时平滑收拢淡出法阵 */
    public static void stopCircle(int casterId) {
        CircleState st = ACTIVE_CIRCLES.get(casterId);
        if (st != null && st.age < st.durationTicks) {
            st.durationTicks = st.age;
        }
    }

    /**
     * 在仰头怪物胸口与玩家胸口/掌心之间生成一条弯曲的苍蓝摄魂魂流 + 目标锁魂印记。
     * 建议在引导期间每 2 tick 对每个被摄魂目标调用一次。
     */
    public static void spawnDrainStream(ClientLevel level, LivingEntity victim, LivingEntity caster,
                                        @Nullable ParticleOptions streamParticle,
                                        @Nullable ParticleOptions lockParticle) {
        ParticleOptions pStream = streamParticle != null ? streamParticle : ParticleTypes.SOUL_FIRE_FLAME;
        ParticleOptions pLock = lockParticle != null ? lockParticle : ParticleTypes.SOUL;

        Vec3 from = new Vec3(victim.getX(), victim.getY() + victim.getBbHeight() * 0.72, victim.getZ());
        Vec3 to = new Vec3(caster.getX(), caster.getY() + caster.getBbHeight() * 0.65, caster.getZ());
        Vec3 delta = to.subtract(from);
        double dist = Math.max(0.5, delta.length());

        for (int i = 0; i < 3; i++) {
            double t = (i + level.random.nextDouble() * 0.65) / 3.0;
            double arcY = Math.sin(t * Math.PI) * Math.min(1.2, dist * 0.18);
            double px = from.x + delta.x * t + (level.random.nextDouble() - 0.5) * 0.14;
            double py = from.y + delta.y * t + arcY;
            double pz = from.z + delta.z * t + (level.random.nextDouble() - 0.5) * 0.14;

            double vx = (delta.x / dist) * 0.24;
            double vy = (delta.y / dist) * 0.24 + (t < 0.45 ? 0.05 : -0.04);
            double vz = (delta.z / dist) * 0.24;
            level.addParticle(pStream, true, px, py, pz, vx, vy, vz);
        }

        if ((victim.tickCount + victim.getId()) % 8 == 0) {
            level.addParticle(pLock, true, from.x, from.y, from.z, 0.0, 0.005, 0.0);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE_CIRCLES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            ACTIVE_CIRCLES.clear();
            return;
        }
        Iterator<Map.Entry<Integer, CircleState>> it = ACTIVE_CIRCLES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, CircleState> entry = it.next();
            CircleState st = entry.getValue();
            st.age++;

            // 引导期内：每 tick 在 9 格贴地圆周刷 6 颗流动灵魂青边界粒子（自动贴合山坡高低！）
            if (st.age <= st.durationTicks) {
                Entity caster = level.getEntity(entry.getKey());
                if (caster != null) {
                    spawnTerrainHuggingRing(level, caster, st);
                }
            }

            if (st.age > st.durationTicks + CircleState.FADE_OUT_TICKS) {
                it.remove();
            }
        }
    }

    private static void spawnTerrainHuggingRing(ClientLevel level, Entity caster, CircleState st) {
        double cx = caster.getX();
        double cy = caster.getY();
        double cz = caster.getZ();
        float expand = Mth.clamp(st.age / CircleState.FADE_IN_TICKS, 0.25F, 1.0F);
        double rad = st.outerRadius * expand;
        double baseAng = st.age * 0.24;

        for (int i = 0; i < 6; i++) {
            double ang = baseAng + (Math.PI * 2.0 * i / 6.0);
            double px = cx + Math.cos(ang) * rad;
            double pz = cz + Math.sin(ang) * rad;
            double py = findSurfaceY(level, px, cy, pz) + 0.14;
            // 沿切线轻旋并微微上升，呈现流动冥域结界感
            double tx = -Math.sin(ang) * 0.05;
            double tz = Math.cos(ang) * 0.05;
            level.addParticle(st.boundaryParticle, true, px, py, pz, tx, 0.045, tz);
        }
    }

    /** 在玩家高度 ±4 格内寻找实心方块顶面，使 9 格边环顺着山坡/台阶自然贴地 */
    private static double findSurfaceY(ClientLevel level, double x, double refY, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int startY = Mth.floor(refY) + 4;
        int minY = Mth.floor(refY) - 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(bx, startY, bz);
        for (int y = startY; y >= minY; y--) {
            pos.setY(y);
            if (!level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                return y + 1.0;
            }
        }
        return refY;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE_CIRCLES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // 关键：使用 RenderType.eyes（纯加法自发光），在黑夜/红土上呈现璀璨冰蓝灵魂光，绝不发灰！
        RenderType additiveType = RenderType.eyes(CIRCLE_TEX);
        VertexConsumer vc = buffers.getBuffer(additiveType);

        for (Map.Entry<Integer, CircleState> entry : ACTIVE_CIRCLES.entrySet()) {
            Entity caster = level.getEntity(entry.getKey());
            if (caster == null) continue;
            CircleState st = entry.getValue();

            float tAge = st.age + pt;
            float intensity;
            float radiusScale;
            if (tAge < CircleState.FADE_IN_TICKS) {
                float u = Mth.clamp(tAge / CircleState.FADE_IN_TICKS, 0.0F, 1.0F);
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                intensity = ease;
                radiusScale = 0.30F + 0.70F * ease;
            } else if (tAge <= st.durationTicks) {
                float pulse = 0.5F + 0.5F * Mth.sin(tAge * 0.24F);
                intensity = 0.88F + 0.12F * pulse;
                radiusScale = 1.0F;
            } else {
                float u = Mth.clamp((tAge - st.durationTicks) / CircleState.FADE_OUT_TICKS, 0.0F, 1.0F);
                intensity = 1.0F - u;
                radiusScale = 1.0F - 0.18F * u;
            }

            if (intensity <= 0.01F) continue;

            double ex = Mth.lerp(pt, caster.xo, caster.getX());
            double ey = Mth.lerp(pt, caster.yo, caster.getY()) + 0.08;
            double ez = Mth.lerp(pt, caster.zo, caster.getZ());
            float r = st.coreRadius * radiusScale;

            // 加法混合通过缩放 RGB 亮度实现丝滑淡入淡出
            float cr = 0.52F * intensity;
            float cg = 0.92F * intensity;
            float cb = 1.00F * intensity;

            poseStack.pushPose();
            poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(tAge * 2.6F));

            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            vc.vertex(mat, -r, 0.0F, -r).color(cr, cg, cb, 1.0F).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat, -r, 0.0F,  r).color(cr, cg, cb, 1.0F).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat,  r, 0.0F,  r).color(cr, cg, cb, 1.0F).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat,  r, 0.0F, -r).color(cr, cg, cb, 1.0F).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();

            poseStack.popPose();
        }
        buffers.endBatch(additiveType);
    }

    private static final class CircleState {
        static final float FADE_IN_TICKS = 7.0F;
        static final float FADE_OUT_TICKS = 7.0F;
        int durationTicks;
        final float coreRadius;
        final float outerRadius;
        ParticleOptions boundaryParticle;
        int age = 0;

        CircleState(int durationTicks, float coreRadius, float outerRadius, ParticleOptions boundaryParticle) {
            this.durationTicks = durationTicks;
            this.coreRadius = coreRadius;
            this.outerRadius = outerRadius;
            this.boundaryParticle = boundaryParticle;
        }
    }
}
