package com.goetyarcana.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import javax.annotation.Nullable;
import java.util.function.ToDoubleFunction;

/**
 * 灵魂濒死（灵魂形态 10 秒）客户端视觉总控（MC 1.20.1 / Forge 原生，零第三方库）：
 *
 * 1) 玩家本体渐隐消散曲线 getBodyAlpha(entity)：
 *    - 剩余 10s -> 6s：1.00 -> 0.72（初入灵体化，略微半透）
 *    - 剩余  6s -> 2s：0.72 -> 0.28（明显半透明幽灵态）
 *    - 剩余  2s -> 0s：0.28 -> 0.00（彻底羽化透明直至完全消失没有！）
 * 2) triggerEnterBurst(...)：濒死触发瞬间脚底灵魂冲击环 + 24 枚冲天残魂火柱；
 * 3) tickEvaporateParticles(...)：每 2 tick 在玩家身体四周蒸腾飘散残魂灵火（最后 3 秒翻倍加速）；
 * 4) VignetteOverlay：第一人称最外圈极薄灵魂青呼吸暗角（中央 85% 全透明不糊脸，最后 3 秒急促泛白预警）。
 */
public final class SoulFormVisualHandler {

    public static final ResourceLocation VIGNETTE_TEX =
            new ResourceLocation("goetyarcana", "textures/gui/soul_form_vignette.png");

    /** 注入回调：返回 < 0 表示未处于灵魂形态；返回 0.0~1.0 表示剩余时间比例 (remainTicks / 200.0) */
    private static ToDoubleFunction<LivingEntity> remainRatioProvider = e -> -1.0;

    private SoulFormVisualHandler() {}

    public static void setRemainRatioProvider(ToDoubleFunction<LivingEntity> provider) {
        remainRatioProvider = provider != null ? provider : (e -> -1.0);
    }

    /** 返回 < 0 表示未处于灵魂形态；否则为 0.0 (即将彻底消散) ~ 1.0 (刚进入 10s) */
    public static float getRemainRatio(LivingEntity entity) {
        double v = remainRatioProvider.applyAsDouble(entity);
        return v < 0.0 ? -1.0F : (float) Mth.clamp(v, 0.0, 1.0);
    }

    /**
     * 计算玩家本体（皮肤 + 盔甲）当前不透明度：
     * 随 10 秒倒计时平滑透明消散，最后归零直至彻底消失！
     */
    public static float getBodyAlpha(LivingEntity entity) {
        float r = getRemainRatio(entity);
        if (r < 0.0F) return 1.0F;
        // 三段平滑渐隐：10s->6s 柔和灵体化，6s->2s 幽灵透明，最后 2s 彻底羽化消失
        if (r >= 0.60F) {
            float u = (r - 0.60F) / 0.40F;
            return Mth.lerp(u, 0.72F, 1.00F);
        }
        if (r >= 0.20F) {
            float u = (r - 0.20F) / 0.40F;
            return Mth.lerp(u, 0.26F, 0.72F);
        }
        float u = r / 0.20F;
        return 0.26F * u * u; // 最后 2 秒丝滑收归 0.00
    }

    /** 濒死触发瞬间爆发：脚底苍蓝灵魂环 + 冲天残魂灵火柱 */
    public static void triggerEnterBurst(ClientLevel level, LivingEntity entity,
                                         @Nullable ParticleOptions wispParticle) {
        ParticleOptions p = wispParticle != null ? wispParticle : ParticleTypes.SOUL_FIRE_FLAME;
        RandomSource rng = level.random;
        double cx = entity.getX();
        double cy = entity.getY();
        double cz = entity.getZ();

        // 1) 脚底扩张灵魂冲击环（18 枚）
        for (int i = 0; i < 18; i++) {
            double ang = (Math.PI * 2.0 * i / 18.0);
            level.addParticle(p, true,
                    cx + Math.cos(ang) * 0.35, cy + 0.15, cz + Math.sin(ang) * 0.35,
                    Math.cos(ang) * 0.24, 0.04, Math.sin(ang) * 0.24);
        }
        // 2) 冲天残魂灵火柱（24 枚）
        for (int i = 0; i < 24; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double rad = 0.15 + rng.nextDouble() * 0.55;
            level.addParticle(p, true,
                    cx + Math.cos(ang) * rad,
                    cy + rng.nextDouble() * entity.getBbHeight(),
                    cz + Math.sin(ang) * rad,
                    (rng.nextDouble() - 0.5) * 0.06,
                    0.12 + rng.nextDouble() * 0.18,
                    (rng.nextDouble() - 0.5) * 0.06);
        }
    }

    /** 灵魂形态持续期间每 tick 调用：不断从身体向上蒸腾残魂灵火（最后 3 秒翻倍加速消散） */
    public static void tickEvaporateParticles(ClientLevel level, LivingEntity entity,
                                              @Nullable ParticleOptions wispParticle) {
        float r = getRemainRatio(entity);
        if (r < 0.0F) return;
        boolean finalThreeSec = r <= 0.30F;
        if (!finalThreeSec && entity.tickCount % 2 != 0) return;

        ParticleOptions p = wispParticle != null ? wispParticle : ParticleTypes.SOUL_FIRE_FLAME;
        RandomSource rng = level.random;
        int count = finalThreeSec ? 3 : 1;
        for (int i = 0; i < count; i++) {
            double px = entity.getX() + (rng.nextDouble() - 0.5) * 0.75;
            double py = entity.getY() + 0.2 + rng.nextDouble() * (entity.getBbHeight() * 0.85);
            double pz = entity.getZ() + (rng.nextDouble() - 0.5) * 0.75;
            double vy = finalThreeSec ? (0.09 + rng.nextDouble() * 0.08) : (0.04 + rng.nextDouble() * 0.04);
            level.addParticle(p, true, px, py, pz,
                    (rng.nextDouble() - 0.5) * 0.03, vy, (rng.nextDouble() - 0.5) * 0.03);
        }
    }

    /**
     * 第一人称最外圈极薄灵魂青呼吸暗角（RegisterGuiOverlaysEvent 中 registerAboveAll 注册）。
     * 中央 85% 完全透明绝不糊脸；最后 3 秒加快泛白脉动预告燃尽！
     */
    public static final class VignetteOverlay implements IGuiOverlay {
        @Override
        public void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                           int screenWidth, int screenHeight) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            float r = getRemainRatio(mc.player);
            if (r < 0.0F) return;

            float age = mc.player.tickCount + partialTick;
            boolean urgent = r <= 0.30F;
            float speed = urgent ? 0.55F : 0.18F;
            float pulse = 0.5F + 0.5F * Mth.sin(age * speed);

            float alpha = urgent ? (0.36F + 0.24F * pulse) : (0.24F + 0.12F * pulse);
            float cr = urgent ? Mth.lerp(pulse, 0.55F, 0.95F) : 0.35F;
            float cg = urgent ? Mth.lerp(pulse, 0.90F, 1.00F) : 0.85F;
            float cb = 1.00F;

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(cr, cg, cb, alpha);
            graphics.blit(VIGNETTE_TEX, 0, 0, 0, 0, screenWidth, screenHeight, screenWidth, screenHeight);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
