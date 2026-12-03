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
 * 1) 贴地渲染半径 9 格的旋转灵魂法阵（展开 7 tick -> 引导呼吸 -> 收拢淡出 7 tick）；
 * 2) spawnDrainStream(...)：在仰头的受控目标与玩家掌心之间生成弯曲上扬后汇入的苍蓝魂流粒子链 + 锁魂印记。
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulSiphonFX {

    private static final ResourceLocation CIRCLE_TEX =
            new ResourceLocation("goetyarcana", "textures/effect/soul_siphon_circle.png");

    /** 默认法阵半径：9 格 */
    public static final float DEFAULT_RADIUS = 9.0F;

    private static final Map<Integer, CircleState> ACTIVE_CIRCLES = new HashMap<>();

    private SoulSiphonFX() {}

    /**
     * 开启或刷新某玩家的地面 9 格冥域法阵（建议在引导开始与每 tick 同步时调用）。
     * @param casterId 施法玩家 entityId
     * @param durationTicks 预计引导总时长（如 50~60 tick = 2.5~3.0 秒）
     */
    public static void startCircle(int casterId, int durationTicks) {
        ACTIVE_CIRCLES.put(casterId, new CircleState(durationTicks, DEFAULT_RADIUS));
    }

    /** 提前中断引导时平滑收拢淡出法阵 */
    public static void stopCircle(int casterId) {
        CircleState st = ACTIVE_CIRCLES.get(casterId);
        if (st != null && st.age < st.durationTicks) {
            st.durationTicks = st.age; // 立刻切入 7 tick 收拢淡出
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

        // 每次生成 3 颗沿弧线飞向玩家的魂流光点（中段轻微上拱，像灵魂从头顶被抽出再俯冲进掌心）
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

        // 每约 8 tick 刷新一次目标胸口锁魂印记
        if ((victim.tickCount + victim.getId()) % 8 == 0) {
            level.addParticle(pLock, true, from.x, from.y, from.z, 0.0, 0.005, 0.0);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE_CIRCLES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE_CIRCLES.clear();
            return;
        }
        Iterator<Map.Entry<Integer, CircleState>> it = ACTIVE_CIRCLES.entrySet().iterator();
        while (it.hasNext()) {
            CircleState st = it.next().getValue();
            st.age++;
            if (st.age > st.durationTicks + CircleState.FADE_OUT_TICKS) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || ACTIVE_CIRCLES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CIRCLE_TEX));

        for (Map.Entry<Integer, CircleState> entry : ACTIVE_CIRCLES.entrySet()) {
            Entity caster = level.getEntity(entry.getKey());
            if (caster == null) continue;
            CircleState st = entry.getValue();

            float tAge = st.age + pt;
            float alpha;
            float radiusScale;
            if (tAge < CircleState.FADE_IN_TICKS) {
                float u = Mth.clamp(tAge / CircleState.FADE_IN_TICKS, 0.0F, 1.0F);
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                alpha = ease * 0.85F;
                radiusScale = 0.25F + 0.75F * ease;
            } else if (tAge <= st.durationTicks) {
                float pulse = 0.5F + 0.5F * Mth.sin(tAge * 0.22F);
                alpha = 0.78F + 0.10F * pulse;
                radiusScale = 1.0F;
            } else {
                float u = Mth.clamp((tAge - st.durationTicks) / CircleState.FADE_OUT_TICKS, 0.0F, 1.0F);
                alpha = (1.0F - u) * 0.80F;
                radiusScale = 1.0F - 0.15F * u;
            }

            if (alpha <= 0.01F) continue;

            double ex = Mth.lerp(pt, caster.xo, caster.getX());
            double ey = Mth.lerp(pt, caster.yo, caster.getY()) + 0.06;
            double ez = Mth.lerp(pt, caster.zo, caster.getZ());
            float r = st.radius * radiusScale;

            poseStack.pushPose();
            poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(tAge * 2.2F));

            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            // 贴地水平四边形（双面可见）
            vc.vertex(mat, -r, 0.0F, -r).color(0.85F, 0.96F, 1.0F, alpha).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat, -r, 0.0F,  r).color(0.85F, 0.96F, 1.0F, alpha).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat,  r, 0.0F,  r).color(0.85F, 0.96F, 1.0F, alpha).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat,  r, 0.0F, -r).color(0.85F, 0.96F, 1.0F, alpha).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();

            poseStack.popPose();
        }
        buffers.endBatch(RenderType.entityTranslucentEmissive(CIRCLE_TEX));
    }

    private static final class CircleState {
        static final float FADE_IN_TICKS = 7.0F;
        static final float FADE_OUT_TICKS = 7.0F;
        int durationTicks;
        final float radius;
        int age = 0;

        CircleState(int durationTicks, float radius) {
            this.durationTicks = durationTicks;
            this.radius = radius;
        }
    }
}
