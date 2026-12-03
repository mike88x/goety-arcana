package com.goetyarcana.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 灵魂追击三合一世界特效总控（MC 1.20.1 / Forge 原生，零第三方库）：
 *
 * 错峰三段式演出（总时长仅 9 tick，高频触发也不糊屏）：
 *   - 0 tick（先导）：B 魂矛穿心 — 沿受击方向高速斜穿目标胸口
 *   - 1 tick（核心）：A 魂刃十字裂空 — 贯穿中心迸发锋利冰青十字光刃星芒
 *   - 2 tick（余韵）：C 苍蓝魂莲绽放 — 通透 4 瓣魂莲波纹轻绽 + 6 枚灵质碎刺爆散
 *
 * 调用方式（客户端收到灵魂追击触发包时调用一行即可）：
 *   SoulPursuitFX.trigger(
 *       target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
 *       dirX, dirY, dirZ,
 *       ModParticles.SOUL_PURSUIT_CROSS.get(),
 *       ModParticles.SOUL_PURSUIT_SPEAR.get(),
 *       ModParticles.SOUL_PURSUIT_LOTUS.get(),
 *       ModParticles.SOUL_PURSUIT_SHARD.get()
 *   );
 * （任意粒子参数传 null 时自动降级原版灵魂粒子，零崩服风险。）
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulPursuitFX {

    private static final List<BurstInstance> ACTIVE = new ArrayList<>();

    private SoulPursuitFX() {}

    /** 便捷重载：直接传目标实体与可选攻击者 */
    public static void trigger(Entity target, @Nullable Entity attacker,
                               @Nullable ParticleOptions cross,
                               @Nullable ParticleOptions spear,
                               @Nullable ParticleOptions lotus,
                               @Nullable ParticleOptions shard) {
        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.55;
        double cz = target.getZ();
        Vec3 dir;
        if (attacker != null) {
            dir = new Vec3(cx - attacker.getX(), 0.25, cz - attacker.getZ()).normalize();
        } else {
            double ang = target.level().random.nextDouble() * Math.PI * 2.0;
            dir = new Vec3(Math.cos(ang), 0.25, Math.sin(ang)).normalize();
        }
        trigger(cx, cy, cz, dir.x, dir.y, dir.z, cross, spear, lotus, shard);
    }

    /** 坐标版入口（适合网络包直接调用） */
    public static void trigger(double x, double y, double z,
                               double dirX, double dirY, double dirZ,
                               @Nullable ParticleOptions cross,
                               @Nullable ParticleOptions spear,
                               @Nullable ParticleOptions lotus,
                               @Nullable ParticleOptions shard) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 dir = new Vec3(dirX, dirY, dirZ);
        if (dir.lengthSqr() < 1.0E-4) {
            dir = new Vec3(1.0, 0.25, 0.0).normalize();
        } else {
            dir = dir.normalize();
        }

        BurstInstance inst = new BurstInstance(
                x, y, z, dir,
                cross != null ? cross : ParticleTypes.SOUL_FIRE_FLAME,
                spear != null ? spear : ParticleTypes.SOUL_FIRE_FLAME,
                lotus != null ? lotus : ParticleTypes.SOUL,
                shard != null ? shard : ParticleTypes.SOUL_FIRE_FLAME
        );
        // 0 tick 立刻播先导「B 魂矛穿心」，零延迟反馈！
        spawnSpearPhase(mc.level, inst);
        ACTIVE.add(inst);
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

        Iterator<BurstInstance> it = ACTIVE.iterator();
        while (it.hasNext()) {
            BurstInstance b = it.next();
            b.age++;
            if (b.age == 1) {
                // 1 tick：核心「A 魂刃十字裂空」
                spawnCrossPhase(level, b);
            } else if (b.age == 2) {
                // 2 tick：余波「C 苍蓝魂莲绽放 + 灵质碎刺」
                spawnLotusAndShardsPhase(level, b);
                it.remove();
            } else {
                it.remove();
            }
        }
    }

    private static void spawnSpearPhase(ClientLevel level, BurstInstance b) {
        // 从受击点后方 0.45 格高速贯穿至前方
        double sx = b.x - b.dir.x * 0.45;
        double sy = b.y + 0.18 - b.dir.y * 0.35;
        double sz = b.z - b.dir.z * 0.45;
        level.addParticle(b.spear, true, sx, sy, sz,
                b.dir.x * 0.28, -0.06, b.dir.z * 0.28);
    }

    private static void spawnCrossPhase(ClientLevel level, BurstInstance b) {
        // 贯穿正中心凌厉十字裂空
        level.addParticle(b.cross, true, b.x, b.y, b.z, 0.0, 0.01, 0.0);
    }

    private static void spawnLotusAndShardsPhase(ClientLevel level, BurstInstance b) {
        // 略微错位 0.08 格绽开苍蓝魂莲波纹（通透不遮中心）
        level.addParticle(b.lotus, true,
                b.x + b.dir.x * 0.08, b.y - 0.05, b.z + b.dir.z * 0.08,
                0.0, 0.015, 0.0);

        // 6 枚短促灵质碎刺沿四周爆散
        RandomSource rng = level.random;
        for (int i = 0; i < 6; i++) {
            double ang = (Math.PI * 2.0 * i / 6.0) + (rng.nextDouble() - 0.5) * 0.45;
            double spd = 0.16 + rng.nextDouble() * 0.14;
            double vx = Math.cos(ang) * spd + b.dir.x * 0.08;
            double vy = (rng.nextDouble() - 0.35) * 0.18;
            double vz = Math.sin(ang) * spd + b.dir.z * 0.08;
            level.addParticle(b.shard, true, b.x, b.y, b.z, vx, vy, vz);
        }
    }

    private static final class BurstInstance {
        final double x, y, z;
        final Vec3 dir;
        final ParticleOptions cross, spear, lotus, shard;
        int age = 0;

        BurstInstance(double x, double y, double z, Vec3 dir,
                      ParticleOptions cross, ParticleOptions spear,
                      ParticleOptions lotus, ParticleOptions shard) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dir = dir;
            this.cross = cross;
            this.spear = spear;
            this.lotus = lotus;
            this.shard = shard;
        }
    }
}
