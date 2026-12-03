package com.goetyarcana.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 「凤凰的恩赐」世界内生物复活粒子演出（直接播在任意复活生物身上，不贴镜头、不挡视野！）。
 *
 * 适用对象：任意触发复活的 LivingEntity（玩家自己、队友、召唤物、Boss 均可，自动按实体宽高适配）。
 *
 * 演出组成（共 18 tick ≈ 0.9 秒）：
 * 1. 瞬间爆发：脚底灵魂涅槃光环 + 背后对称展翼灵魂凤羽弧流 + 涅槃音效；
 * 2. 持续 18 tick：绕着复活生物身体从脚底盘旋升腾至头顶的双螺旋灵魂凤羽 & 星芒柱！
 *
 * 接入方式（客户端收到复活广播包后，传入复活实体 ID 调 1 行即可）：
 *     PhoenixRebirthWorldFX.spawnOnEntity(entityId, featherParticle, sparkParticle);
 * 若尚未注册自定义粒子，featherParticle / sparkParticle 可直接传 null，自动平滑降级为
 * ParticleTypes.SOUL_FIRE_FLAME / ParticleTypes.END_ROD！
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class PhoenixRebirthWorldFX {

    private static final List<ActiveRebirth> ACTIVE = new ArrayList<>();

    private PhoenixRebirthWorldFX() {}

    /**
     * 在指定实体身上触发世界内灵魂凤凰涅槃粒子演出（推荐）。
     *
     * @param entityId        要复活的生物 entityId（客户端会实时追踪其坐标）
     * @param featherParticle 自定义灵魂凤羽粒子（可为 null，自动降级为 SOUL_FIRE_FLAME）
     * @param sparkParticle   自定义灵魂星芒粒子（可为 null，自动降级为 END_ROD）
     */
    public static void spawnOnEntity(int entityId, ParticleOptions featherParticle, ParticleOptions sparkParticle) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity target = level.getEntity(entityId);
        if (target == null) return;

        ParticleOptions feather = featherParticle != null ? featherParticle : ParticleTypes.SOUL_FIRE_FLAME;
        ParticleOptions spark = sparkParticle != null ? sparkParticle : ParticleTypes.END_ROD;

        // 1) 空间定位音效（附近队友也能听到）
        level.playLocalSound(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.85F, 1.18F, false);
        level.playLocalSound(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.90F, 1.30F, false);

        // 2) 瞬间脚底涅槃光环（24 颗灵魂火 + 星芒向外扩散）
        double radius = Math.max(0.65, target.getBbWidth() * 0.85);
        double bx = target.getX();
        double by = target.getY() + 0.12;
        double bz = target.getZ();
        for (int i = 0; i < 24; i++) {
            double ang = (Mth.TWO_PI * i) / 24.0;
            double cx = Math.cos(ang);
            double cz = Math.sin(ang);
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    bx + cx * radius * 0.5, by, bz + cz * radius * 0.5,
                    cx * 0.14, 0.04, cz * 0.14);
            if (i % 2 == 0) {
                level.addParticle(spark,
                        bx + cx * radius * 0.8, by + 0.08, bz + cz * radius * 0.8,
                        cx * 0.08, 0.08, cz * 0.08);
            }
        }

        // 3) 背后对称展翼灵魂凤羽弧流（按生物朝向在左右展开一对灵魂羽翼粒子！）
        float yawRad = target.getYRot() * Mth.DEG_TO_RAD;
        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);
        double backX = Math.sin(yawRad);
        double backZ = -Math.cos(yawRad);
        double midY = target.getY() + target.getBbHeight() * 0.58;
        double wingSpan = Math.max(1.25, target.getBbWidth() * 1.65);

        for (int side : new int[]{-1, 1}) {
            for (int k = 1; k <= 10; k++) {
                double frac = k / 10.0;
                double lateral = side * frac * wingSpan;
                double lift = Math.sin(frac * Math.PI * 0.85) * 0.65 - 0.15 * frac;
                double sweepBack = 0.25 + frac * 0.55;

                double px = bx + rightX * lateral + backX * sweepBack;
                double py = midY + lift;
                double pz = bz + rightZ * lateral + backZ * sweepBack;

                double vx = rightX * (side * 0.06) + backX * 0.04;
                double vy = 0.05 + frac * 0.06;
                double vz = rightZ * (side * 0.06) + backZ * 0.04;

                level.addParticle(feather, px, py, pz, vx, vy, vz);
                if (k % 2 == 0) {
                    level.addParticle(spark, px, py + 0.05, pz, vx * 0.6, vy * 0.7, vz * 0.6);
                }
            }
        }

        // 4) 注册持续 18 tick 的双螺旋绕身升腾羽柱
        ACTIVE.add(new ActiveRebirth(entityId, feather, spark, 18));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            ACTIVE.clear();
            return;
        }

        Iterator<ActiveRebirth> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ActiveRebirth fx = it.next();
            Entity target = level.getEntity(fx.entityId);
            if (target == null || !target.isAlive() || fx.age >= fx.duration) {
                it.remove();
                continue;
            }

            float progress = (float) fx.age / (float) fx.duration;
            double r = Math.max(0.55, target.getBbWidth() * 0.75) * (1.0 - 0.25 * progress);
            double y = target.getY() + progress * (target.getBbHeight() + 0.35);

            // 双螺旋相位（对称两股从脚底盘旋升到头顶）
            for (int arm = 0; arm < 2; arm++) {
                double ang = fx.age * 0.58 + arm * Math.PI;
                double px = target.getX() + Math.cos(ang) * r;
                double pz = target.getZ() + Math.sin(ang) * r;

                level.addParticle(fx.feather, px, y, pz,
                        -Math.sin(ang) * 0.03, 0.07, Math.cos(ang) * 0.03);
                if (fx.age % 2 == 0) {
                    level.addParticle(fx.spark, px, y + 0.08, pz, 0.0, 0.05, 0.0);
                }
                if (fx.age % 3 == 0) {
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, px, y, pz, 0.0, 0.04, 0.0);
                }
            }
            fx.age++;
        }
    }

    private static final class ActiveRebirth {
        final int entityId;
        final ParticleOptions feather;
        final ParticleOptions spark;
        final int duration;
        int age = 0;

        ActiveRebirth(int entityId, ParticleOptions feather, ParticleOptions spark, int duration) {
            this.entityId = entityId;
            this.feather = feather;
            this.spark = spark;
            this.duration = duration;
        }
    }
}
