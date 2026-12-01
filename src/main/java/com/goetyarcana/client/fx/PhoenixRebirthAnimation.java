package com.goetyarcana.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 「凤凰的恩赐」触发复活时的客户端涅槃演出（MC 1.20.1 / Forge 原生，零第三方库）。
 *
 * 接入方式（服务端复活触发后发包到客户端，调用 1 行即可）：
 *     PhoenixRebirthAnimation.trigger();
 *
 * 演出节奏（共 28 tick ≈ 1.4 秒）：
 * - 0..6 tick  ：屏幕边缘圣洁青白圣光脉冲 + 中央凤徽旋转放大弹出
 * - 4..18 tick ：凤徽背后华丽灵魂凤翼从收拢迅猛舒展至全幅（easeOutBack）
 * - 18..28 tick：整体优雅上浮淡出，伴随世界内螺旋上升的灵魂火与凤羽粒子爆发
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class PhoenixRebirthAnimation {

    private static final ResourceLocation TEX_EMBLEM =
            new ResourceLocation("goetyarcana", "textures/gui/phoenix_rebirth_emblem.png");
    private static final ResourceLocation TEX_WINGS =
            new ResourceLocation("goetyarcana", "textures/gui/phoenix_rebirth_wings.png");

    private static final int TOTAL_TICKS = 28;
    private static int activeTicks = -1;

    private PhoenixRebirthAnimation() {}

    /** 在客户端触发一次完整的灵魂凤凰涅槃复活动画与音效/粒子 */
    public static void trigger() {
        activeTicks = 0;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return;

        // 播放圣洁涅槃音效（图腾复活 + 烈焰翼展层次）
        player.playSound(SoundEvents.TOTEM_USE, 0.95F, 1.18F);
        player.playSound(SoundEvents.PHANTOM_FLAP, 0.85F, 1.35F);

        // 世界内爆发：双层螺旋上升灵魂火光环（队友在第三人称也能清楚看到！）
        double px = player.getX();
        double py = player.getY() + 0.9;
        double pz = player.getZ();
        for (int i = 0; i < 42; i++) {
            double ang = (Math.PI * 2.0 * i) / 21.0;
            double radius = 0.6 + (i / 42.0) * 1.4;
            double vx = Math.cos(ang) * 0.16;
            double vz = Math.sin(ang) * 0.16;
            double vy = 0.12 + (i % 7) * 0.035;
            mc.level.addParticle(
                    ParticleTypes.SOUL_FIRE_FLAME,
                    px + Math.cos(ang) * radius * 0.4,
                    py + (i / 42.0) * 1.2 - 0.5,
                    pz + Math.sin(ang) * radius * 0.4,
                    vx, vy, vz
            );
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || activeTicks < 0) return;
        activeTicks++;
        if (activeTicks >= TOTAL_TICKS) {
            activeTicks = -1;
        }
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiOverlayEvent.Post event) {
        if (activeTicks < 0) return;
        // 只在最终热键栏/全屏层后绘制一次，避免同一帧重复叠画
        if (!event.getOverlay().id().getPath().equals("hotbar")) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = event.getWindow().getGuiScaledWidth();
        int sh = event.getWindow().getGuiScaledHeight();
        float t = (activeTicks + event.getPartialTick()) / (float) TOTAL_TICKS; // 0..1

        // 1) 屏幕边缘柔和圣光闪白（0..0.35 快速退去，不晃眼）
        if (t < 0.38F) {
            float flash = (1.0F - t / 0.38F);
            int alpha = (int) (flash * flash * 92.0F);
            int color = (alpha << 24) | 0x9FE8FF;
            g.fill(0, 0, sw, sh, color);
        }

        // 2) 计算整体淡入/淡出透明度与优雅上浮位移
        float alpha;
        if (t < 0.14F) {
            alpha = t / 0.14F;
        } else if (t > 0.68F) {
            alpha = 1.0F - (t - 0.68F) / 0.32F;
        } else {
            alpha = 1.0F;
        }
        alpha = Mth.clamp(alpha, 0.0F, 1.0F);
        float floatY = -18.0F * t * t;

        // 3) 展开灵魂凤翼（横向从 0.25 -> 1.45 迅猛展翼）
        float wingT = Mth.clamp((t - 0.06F) / 0.34F, 0.0F, 1.0F);
        float wingEase = 1.0F - (1.0F - wingT) * (1.0F - wingT) * (1.0F - wingT);
        float wingScaleX = 0.25F + 1.25F * wingEase;
        float wingScaleY = 0.70F + 0.55F * wingEase;

        // 4) 中央涅槃凤徽（弹性弹出 + 轻微旋转归正）
        float embT = Mth.clamp(t / 0.26F, 0.0F, 1.0F);
        float embScale = 0.45F + 0.80F * (1.0F - (1.0F - embT) * (1.0F - embT));
        float embRot = (1.0F - embT) * (1.0F - embT) * -35.0F;

        PoseStack pose = g.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 绘制展开灵魂凤翼
        pose.pushPose();
        pose.translate(sw * 0.5F, sh * 0.46F + floatY, 0.0F);
        pose.scale(wingScaleX, wingScaleY, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha * 0.92F);
        g.blit(TEX_WINGS, -64, -32, 0, 0, 128, 64, 128, 64);
        pose.popPose();

        // 绘制中央涅槃凤徽
        pose.pushPose();
        pose.translate(sw * 0.5F, sh * 0.46F + floatY, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(embRot));
        pose.scale(embScale, embScale, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        g.blit(TEX_EMBLEM, -32, -32, 0, 0, 64, 64, 64, 64);
        pose.popPose();

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }
}
