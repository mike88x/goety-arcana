package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Phase 3 方案 B：限定精英怪「尖啸拼骸」顶部自定义电影横幅登场 & 双色灵魂盾血条 HUD。
 * <p>纯原生 {@code GuiGraphics} 绘制，零第三方库依赖：登场前 70 ticks 展开暗渊横幅与副标题揭示，随后平滑转为紧凑顶端血条。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShriekBossBannerHud implements IGuiOverlay {

    private static final int INTRO_TICKS = 70;

    private static int trackedEntityId = -1;
    private static float hpRatio = 1.0F;
    private static float shieldRatio = 0.0F;
    private static int ttlTicks = 0;
    private static int introAgeTicks = 0;
    private static boolean introActive = false;

    private ShriekBossBannerHud() {
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "shriek_boss_banner",
                new ShriekBossBannerHud());
    }

    public static void updateBanner(int entityId, float hp, float shield, boolean showIntroBanner, int ttl) {
        if (ttl <= 0) {
            if (entityId == trackedEntityId || entityId < 0) {
                clear();
            }
            return;
        }
        boolean switched = (entityId != trackedEntityId);
        trackedEntityId = entityId;
        hpRatio = Mth.clamp(hp, 0.0F, 1.0F);
        shieldRatio = Mth.clamp(shield, 0.0F, 1.0F);
        ttlTicks = Math.min(200, ttl);
        if (showIntroBanner && (switched || !introActive)) {
            introActive = true;
            introAgeTicks = 0;
        }
    }

    public static void tickClient() {
        if (ttlTicks > 0) {
            ttlTicks--;
            if (ttlTicks <= 0) {
                clear();
                return;
            }
        }
        if (introActive) {
            introAgeTicks++;
            if (introAgeTicks >= INTRO_TICKS) {
                introActive = false;
            }
        }
    }

    public static void clear() {
        trackedEntityId = -1;
        hpRatio = 0.0F;
        shieldRatio = 0.0F;
        ttlTicks = 0;
        introAgeTicks = 0;
        introActive = false;
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (ttlTicks <= 0 || trackedEntityId < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        float fade = ttlTicks < 10 ? (ttlTicks / 10.0F) : 1.0F;
        String title = Component.translatable("entity.goetyarcana.shriek_amalgam").getString();
        String subtitle = Component.translatable("hud.goetyarcana.shriek_amalgam.subtitle").getString();

        if (introActive) {
            float p = Mth.clamp((introAgeTicks + partialTick) / (float) INTRO_TICKS, 0.0F, 1.0F);
            float openAlpha = p < 0.18F ? (p / 0.18F) : (p > 0.85F ? (1.0F - (p - 0.85F) / 0.15F) : 1.0F);
            float alpha = fade * openAlpha;

            int bw = Math.min(460, screenWidth - 40);
            int bh = 54;
            int bx = (screenWidth - bw) / 2;
            int by = 14;

            int bgA = toByte(0.76F * alpha);
            graphics.fill(bx, by, bx + bw, by + bh, (bgA << 24) | 0x090C18);

            // 幽青上边 & 炽紫下边电影细线
            int lineW = Math.round(bw * Mth.clamp(p / 0.25F, 0.0F, 1.0F));
            int lx0 = screenWidth / 2 - lineW / 2;
            graphics.fill(lx0, by, lx0 + lineW, by + 1, (toByte(alpha) << 24) | 0x4CE8FC);
            graphics.fill(lx0 + 20, by + bh - 1, lx0 + Math.max(20, lineW - 20), by + bh, (toByte(alpha) << 24) | 0xC468FF);

            int subCol = (toByte(0.90F * alpha) << 24) | 0xA0ECFF;
            int titleCol = (toByte(alpha) << 24) | 0xF0CEFF;
            int sw = mc.font.width(subtitle);
            int tw = mc.font.width(title);
            graphics.drawString(mc.font, subtitle, (screenWidth - sw) / 2, by + 7, subCol, true);
            graphics.drawString(mc.font, title, (screenWidth - tw) / 2, by + 20, titleCol, true);

            // 展开动画双色血条
            int barW = Math.min(300, bw - 48);
            int barX = (screenWidth - barW) / 2;
            int barY = by + 37;
            drawDualHealthBar(graphics, barX, barY, barW, 6, hpRatio * Mth.clamp(p / 0.55F, 0.0F, 1.0F), shieldRatio, alpha);
        } else {
            // 常驻紧凑顶端精英血条
            int barW = Math.min(260, screenWidth - 80);
            int barX = (screenWidth - barW) / 2;
            int barY = 20;
            int tw = mc.font.width(title);
            int titleCol = (toByte(fade) << 24) | 0xE6C4FF;
            graphics.fill(barX - 8, barY - 14, barX + barW + 8, barY + 11, (toByte(0.45F * fade) << 24) | 0x090C18);
            graphics.drawString(mc.font, title, (screenWidth - tw) / 2, barY - 11, titleCol, true);
            drawDualHealthBar(graphics, barX, barY, barW, 6, hpRatio, shieldRatio, fade);
        }
    }

    private static void drawDualHealthBar(GuiGraphics graphics, int x, int y, int w, int h,
                                          float hp, float shield, float alpha) {
        int bgA = toByte(0.85F * alpha);
        int aByte = toByte(alpha);
        graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, (bgA << 24) | 0x161B2E);

        int hpW = Math.round(w * Mth.clamp(hp, 0.0F, 1.0F));
        if (hpW > 0) {
            graphics.fill(x, y, x + hpW, y + h, (aByte << 24) | 0x3FD4F4);
            graphics.fill(x, y, x + hpW, y + 2, (aByte << 24) | 0x9EF6FF);
        }
        if (shield > 0.005F) {
            int shW = Math.round(w * Mth.clamp(shield, 0.0F, 1.0F));
            graphics.fill(x, y, x + shW, y + h, (toByte(0.75F * alpha) << 24) | 0xBE5CFF);
            graphics.fill(x + shW - 2, y, x + shW, y + h, (aByte << 24) | 0xF2D4FF);
        }
    }

    private static int toByte(float f) {
        return Mth.clamp(Math.round(f * 255.0F), 0, 255);
    }
}
