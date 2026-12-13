package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekPhase3Visuals;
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
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * Phase 3 方案 B V2：限定精英怪「尖啸拼骸」顶部电影横幅 & 三段暗金铆钉「缝合器官血条」HUD。
 * <ul>
 *   <li>段 3（100%→66%）：暗渊裂紫·潜猎兽躯；</li>
 *   <li>段 2（66%→33%）：幽青魂火·提灯魂笼；</li>
 *   <li>段 1（33%→0%）：炽白青呼吸·破笼裸核狂啸；</li>
 *   <li>33% / 66% 刻度嵌暗金缝合铆钉，击穿瞬间触发金白裂光爆闪与微震，并支持 1B 献祭血统徽章与破核蓄力警示条。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShriekBossBannerHud implements IGuiOverlay {

    private static final int INTRO_TICKS = 70;
    private static final int SNAP_DURATION = 16;

    private static int trackedEntityId = -1;
    private static float hpRatio = 1.0F;
    private static float displayTrailHp = 1.0F;
    private static float prevHpRatio = 1.0F;
    private static float shieldRatio = 0.0F;
    private static int lineage = ShriekPhase3Visuals.LINEAGE_NONE;
    private static boolean coreExposed = false;
    private static boolean coreCharging = false;
    private static int rivetSnapTicks66 = 0;
    private static int rivetSnapTicks33 = 0;
    private static int ttlTicks = 0;
    private static int introAgeTicks = 0;
    private static int hudTicks = 0;
    private static boolean introActive = false;
    private static Boolean topTooltipModLoaded;

    private ShriekBossBannerHud() {
    }

    private static boolean hasTopTooltipMod() {
        if (topTooltipModLoaded == null) {
            try {
                ModList modList = ModList.get();
                topTooltipModLoaded = modList != null && (
                        modList.isLoaded("jade")
                                || modList.isLoaded("wthit")
                                || modList.isLoaded("theoneprobe")
                );
            } catch (Throwable ignored) {
                topTooltipModLoaded = Boolean.FALSE;
            }
        }
        return topTooltipModLoaded;
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "shriek_boss_banner",
                new ShriekBossBannerHud());
    }

    /** V1 兼容入口：自动按 33% 血线点亮破笼裸核态。 */
    public static void updateBanner(int entityId, float hp, float shield, boolean showIntroBanner, int ttl) {
        float clamped = Mth.clamp(hp, 0.0F, 1.0F);
        updateBannerEx(entityId, clamped, shield, ShriekPhase3Visuals.LINEAGE_NONE,
                clamped <= 0.33F, false, showIntroBanner, ttl);
    }

    /** V2 增强入口：完整接收三段铆钉、献祭血统、破笼裸核与蓄力可打断提示。 */
    public static void updateBannerEx(int entityId, float hp, float shield,
                                      int bloodLineage, boolean isCoreExposed, boolean isCoreCharging,
                                      boolean showIntroBanner, int ttl) {
        if (ttl <= 0) {
            if (entityId == trackedEntityId || entityId < 0) {
                clear();
            }
            return;
        }
        boolean switched = (entityId != trackedEntityId);
        float newHp = Mth.clamp(hp, 0.0F, 1.0F);
        if (switched) {
            trackedEntityId = entityId;
            prevHpRatio = newHp;
            displayTrailHp = newHp;
            rivetSnapTicks66 = 0;
            rivetSnapTicks33 = 0;
        } else {
            if (prevHpRatio > 0.66F && newHp <= 0.66F) {
                rivetSnapTicks66 = SNAP_DURATION;
            }
            if (prevHpRatio > 0.33F && newHp <= 0.33F) {
                rivetSnapTicks33 = SNAP_DURATION;
            }
            prevHpRatio = newHp;
            if (newHp > displayTrailHp) {
                displayTrailHp = newHp;
            }
        }
        hpRatio = newHp;
        shieldRatio = Mth.clamp(shield, 0.0F, 1.0F);
        lineage = bloodLineage;
        coreExposed = isCoreExposed || (newHp <= 0.33F);
        coreCharging = isCoreCharging;
        ttlTicks = Math.min(200, ttl);
        if (showIntroBanner && (switched || !introActive)) {
            introActive = true;
            introAgeTicks = 0;
        }
    }

    public static void tickClient() {
        hudTicks++;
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
        if (displayTrailHp > hpRatio) {
            displayTrailHp = Math.max(hpRatio, displayTrailHp - Math.max(0.004F, (displayTrailHp - hpRatio) * 0.14F));
        } else {
            displayTrailHp = hpRatio;
        }
        if (rivetSnapTicks66 > 0) {
            rivetSnapTicks66--;
        }
        if (rivetSnapTicks33 > 0) {
            rivetSnapTicks33--;
        }
    }

    public static void clear() {
        trackedEntityId = -1;
        hpRatio = 0.0F;
        displayTrailHp = 0.0F;
        prevHpRatio = 1.0F;
        shieldRatio = 0.0F;
        lineage = ShriekPhase3Visuals.LINEAGE_NONE;
        coreExposed = false;
        coreCharging = false;
        rivetSnapTicks66 = 0;
        rivetSnapTicks33 = 0;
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
        float animT = hudTicks + partialTick;
        String title = Component.translatable("entity.goetyarcana.shriek_amalgam").getString();
        String subtitle = Component.translatable("hud.goetyarcana.shriek_amalgam.subtitle").getString();

        // 破钉震动偏移
        int shakeX = 0;
        int shakeY = 0;
        int maxSnap = Math.max(rivetSnapTicks66, rivetSnapTicks33);
        if (maxSnap > 0) {
            float amp = (maxSnap / (float) SNAP_DURATION) * 2.0F;
            shakeX = Math.round(Mth.sin(animT * 2.6F) * amp);
            shakeY = Math.round(Mth.cos(animT * 3.1F) * amp * 0.5F);
        }

        // 检测到 Jade / WTHIT / TOP 时平稳下移 78px，彻底避开含药水状态行的 7 行详细实体 Jade 框；未装时保持贴顶原位
        int topOffset = (hasTopTooltipMod() && screenHeight >= 220) ? 78 : 0;

        if (introActive) {
            float p = Mth.clamp((introAgeTicks + partialTick) / (float) INTRO_TICKS, 0.0F, 1.0F);
            float openAlpha = p < 0.18F ? (p / 0.18F) : (p > 0.85F ? (1.0F - (p - 0.85F) / 0.15F) : 1.0F);
            float alpha = fade * openAlpha;

            int bw = Math.min(460, screenWidth - 40);
            int bh = 58;
            int bx = (screenWidth - bw) / 2 + shakeX;
            int by = 14 + topOffset + shakeY;

            int bgA = toByte(0.78F * alpha);
            graphics.fill(bx, by, bx + bw, by + bh, (bgA << 24) | 0x090C18);

            // 幽青上边 & 炽紫下边电影细线 + 暗金角铆钉
            int lineW = Math.round(bw * Mth.clamp(p / 0.25F, 0.0F, 1.0F));
            int lx0 = (screenWidth / 2 + shakeX) - lineW / 2;
            graphics.fill(lx0, by, lx0 + lineW, by + 1, (toByte(alpha) << 24) | 0x4CE8FC);
            graphics.fill(lx0 + 20, by + bh - 1, lx0 + Math.max(20, lineW - 20), by + bh, (toByte(alpha) << 24) | 0xC468FF);

            int subCol = (toByte(0.92F * alpha) << 24) | 0xA0ECFF;
            int sw = mc.font.width(subtitle);
            graphics.drawString(mc.font, subtitle, (screenWidth - sw) / 2 + shakeX, by + 6, subCol, true);

            drawTitleWithLineageBadge(mc, graphics, screenWidth / 2 + shakeX, by + 19, title, lineage, alpha);

            // 展开动画三段暗金铆钉血条
            int barW = Math.min(306, bw - 48);
            int barX = (screenWidth - barW) / 2 + shakeX;
            int barY = by + 37;
            float openHp = hpRatio * Mth.clamp(p / 0.55F, 0.0F, 1.0F);
            float openTrail = Math.max(openHp, displayTrailHp * Mth.clamp(p / 0.55F, 0.0F, 1.0F));
            drawSegmentedHealthBar(graphics, barX, barY, barW, 8, openHp, openTrail, shieldRatio,
                    coreExposed, coreCharging, rivetSnapTicks66, rivetSnapTicks33, animT, alpha);
        } else {
            // 常驻紧凑顶端三段暗金铆钉精英血条
            int barW = Math.min(272, screenWidth - 80);
            int barX = (screenWidth - barW) / 2 + shakeX;
            int barY = 20 + topOffset + shakeY;
            boolean showPhaseInvuln = !coreCharging && shieldRatio > 0.005F;
            int panelBottom = (coreCharging || showPhaseInvuln) ? barY + 23 : barY + 13;
            graphics.fill(barX - 10, barY - 15, barX + barW + 10, panelBottom, (toByte(0.52F * fade) << 24) | 0x090C18);

            drawTitleWithLineageBadge(mc, graphics, screenWidth / 2 + shakeX, barY - 12, title, lineage, fade);
            drawSegmentedHealthBar(graphics, barX, barY, barW, 8, hpRatio, displayTrailHp, shieldRatio,
                    coreExposed, coreCharging, rivetSnapTicks66, rivetSnapTicks33, animT, fade);

            if (coreCharging) {
                String warnKey = coreExposed
                        ? "hud.goetyarcana.shriek_amalgam.core_laser"
                        : "hud.goetyarcana.shriek_amalgam.core_charging";
                String warn = Component.translatable(warnKey).getString();
                float pulse = 0.65F + 0.35F * Mth.sin(animT * 0.45F);
                int warnRgb = coreExposed ? 0xE294FF : 0xA8F6FF;
                int warnCol = (toByte(fade * pulse) << 24) | warnRgb;
                int ww = mc.font.width(warn);
                graphics.drawString(mc.font, warn, (screenWidth - ww) / 2 + shakeX, barY + 13, warnCol, true);
            } else if (showPhaseInvuln) {
                String invulnTxt = Component.translatable("hud.goetyarcana.shriek_amalgam.phase_invuln").getString();
                float pulse = 0.68F + 0.32F * Mth.sin(animT * 0.32F);
                int invCol = (toByte(fade * pulse) << 24) | 0xF2D488;
                int iw = mc.font.width(invulnTxt);
                graphics.drawString(mc.font, invulnTxt, (screenWidth - iw) / 2 + shakeX, barY + 13, invCol, true);
            }
        }
    }

    private static void drawTitleWithLineageBadge(Minecraft mc, GuiGraphics graphics, int centerX, int y,
                                                  String title, int lineageId, float alpha) {
        int aByte = toByte(alpha);
        int titleCol = (aByte << 24) | 0xF0CEFF;
        String badgeText = getLineageBadgeText(lineageId);
        if (badgeText == null) {
            int tw = mc.font.width(title);
            graphics.drawString(mc.font, title, centerX - tw / 2, y, titleCol, true);
            return;
        }
        int tw = mc.font.width(title);
        int bw = mc.font.width(badgeText) + 8;
        int gap = 6;
        int totalW = tw + gap + bw;
        int startX = centerX - totalW / 2;

        graphics.drawString(mc.font, title, startX, y, titleCol, true);

        int bx0 = startX + tw + gap;
        int by0 = y - 1;
        int bx1 = bx0 + bw;
        int by1 = y + 9;

        int borderRgb = switch (lineageId) {
            case ShriekPhase3Visuals.LINEAGE_WRAITH -> 0x52E6FF;
            case ShriekPhase3Visuals.LINEAGE_LANTERN -> 0xE8C468;
            case ShriekPhase3Visuals.LINEAGE_STALKER -> 0xC868FF;
            default -> 0xF2D488;
        };
        int fillRgb = switch (lineageId) {
            case ShriekPhase3Visuals.LINEAGE_WRAITH -> 0x0C2232;
            case ShriekPhase3Visuals.LINEAGE_LANTERN -> 0x261E10;
            case ShriekPhase3Visuals.LINEAGE_STALKER -> 0x221034;
            default -> 0x1D1432;
        };

        graphics.fill(bx0, by0, bx1, by1, (toByte(0.90F * alpha) << 24) | fillRgb);
        if (lineageId == ShriekPhase3Visuals.LINEAGE_TRINITY) {
            // 三渊畸变：上青下紫暗金双边渐变边框
            graphics.fill(bx0, by0, bx1, by0 + 1, (aByte << 24) | 0x56ECFF);
            graphics.fill(bx0, by1 - 1, bx1, by1, (aByte << 24) | 0xCE6EFF);
            graphics.fill(bx0, by0, bx0 + 1, by1, (aByte << 24) | 0xF2D488);
            graphics.fill(bx1 - 1, by0, bx1, by1, (aByte << 24) | 0xF2D488);
        } else {
            graphics.fill(bx0, by0, bx1, by0 + 1, (aByte << 24) | borderRgb);
            graphics.fill(bx0, by1 - 1, bx1, by1, (aByte << 24) | borderRgb);
            graphics.fill(bx0, by0, bx0 + 1, by1, (aByte << 24) | borderRgb);
            graphics.fill(bx1 - 1, by0, bx1, by1, (aByte << 24) | borderRgb);
        }
        int txtRgb = (lineageId == ShriekPhase3Visuals.LINEAGE_TRINITY) ? 0xFFF2C8 : borderRgb;
        graphics.drawString(mc.font, badgeText, bx0 + 4, y, (aByte << 24) | txtRgb, false);
    }

    private static String getLineageBadgeText(int lineageId) {
        return switch (lineageId) {
            case ShriekPhase3Visuals.LINEAGE_WRAITH ->
                    Component.translatable("hud.goetyarcana.shriek_amalgam.lineage.wraith").getString();
            case ShriekPhase3Visuals.LINEAGE_LANTERN ->
                    Component.translatable("hud.goetyarcana.shriek_amalgam.lineage.lantern").getString();
            case ShriekPhase3Visuals.LINEAGE_STALKER ->
                    Component.translatable("hud.goetyarcana.shriek_amalgam.lineage.stalker").getString();
            case ShriekPhase3Visuals.LINEAGE_TRINITY ->
                    Component.translatable("hud.goetyarcana.shriek_amalgam.lineage.trinity").getString();
            default -> null;
        };
    }

    private static void drawSegmentedHealthBar(GuiGraphics graphics, int x, int y, int w, int h,
                                               float hp, float trailHp, float shield,
                                               boolean isCoreExposed, boolean isCoreCharging,
                                               int snap66, int snap33, float animT, float alpha) {
        int aByte = toByte(alpha);
        int bgA = toByte(0.92F * alpha);

        // 1. 暗金铆钉外框与深黑曜石底板
        int frameRgb = isCoreExposed
                ? lerpRgb(0x8A6A32, 0x70F0FF, 0.35F + 0.35F * Mth.sin(animT * 0.30F))
                : 0x8A6A32;
        graphics.fill(x - 2, y - 2, x + w + 2, y + h + 2, (aByte << 24) | frameRgb);
        graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, (bgA << 24) | 0x0B0E1A);

        // 四角 2x2 暗金高光铆钉
        int cornerCol = (aByte << 24) | 0xF2D488;
        graphics.fill(x - 2, y - 2, x, y, cornerCol);
        graphics.fill(x + w, y - 2, x + w + 2, y, cornerCol);
        graphics.fill(x - 2, y + h, x, y + h + 2, cornerCol);
        graphics.fill(x + w, y + h, x + w + 2, y + h + 2, cornerCol);

        int x33 = x + Math.round(w * 0.33F);
        int x66 = x + Math.round(w * 0.66F);

        int hpW = Math.round(w * Mth.clamp(hp, 0.0F, 1.0F));
        int trailW = Math.round(w * Mth.clamp(Math.max(hp, trailHp), 0.0F, 1.0F));

        // 2. 白光伤痕缓降尾迹
        if (trailW > hpW) {
            int trailCol = (toByte(0.72F * alpha) << 24) | 0xEAD8FF;
            graphics.fill(x + hpW, y, x + trailW, y + h, trailCol);
        }

        // 3. 三段缝合器官色彩填充（0~33% 炽白青裸核 | 33~66% 幽青提灯笼 | 66~100% 暗渊裂紫）
        if (hpW > 0) {
            int end1 = Math.min(x + hpW, x33);
            if (end1 > x) {
                float breath = isCoreExposed ? (0.5F + 0.5F * Mth.sin(animT * 0.36F)) : 0.15F;
                int coreBody = lerpRgb(0x5AE6FF, 0xC8FAFF, breath);
                graphics.fill(x, y, end1, y + h, (aByte << 24) | coreBody);
                graphics.fill(x, y, end1, y + 2, (aByte << 24) | 0xFFFFFF);
            }
            int end2 = Math.min(x + hpW, x66);
            if (end2 > x33) {
                graphics.fill(x33, y, end2, y + h, (aByte << 24) | 0x28BEE4);
                graphics.fill(x33, y, end2, y + 2, (aByte << 24) | 0x98F4FF);
            }
            int end3 = x + hpW;
            if (end3 > x66) {
                graphics.fill(x66, y, end3, y + h, (aByte << 24) | 0x964CFF);
                graphics.fill(x66, y, end3, y + 2, (aByte << 24) | 0xDEAEFF);
            }
            // 当前血线前端高光切边
            graphics.fill(x + hpW - 1, y, x + hpW, y + h, (aByte << 24) | 0xFFFFFF);
        }

        // 4. 魂盾顶缘细条（保留完整三段色识别度）
        if (shield > 0.005F) {
            int shW = Math.round(w * Mth.clamp(shield, 0.0F, 1.0F));
            graphics.fill(x, y, x + shW, y + 2, (toByte(0.90F * alpha) << 24) | 0xD278FF);
            graphics.fill(x + shW - 2, y, x + shW, y + 4, (aByte << 24) | 0xF8E0FF);
        }

        // 5. 33% / 66% 两枚暗金缝合铆钉（完整 -> 破钉金白爆闪 -> 暗灰断钉）
        drawRivet(graphics, x33, y, h, hp > 0.33F, snap33, alpha);
        drawRivet(graphics, x66, y, h, hp > 0.66F, snap66, alpha);

        // 6. 胸口核心蓄力警示细条
        if (isCoreCharging) {
            float p = 0.5F + 0.5F * Mth.sin(animT * 0.55F);
            int chgCol = (aByte << 24) | lerpRgb(0xB858FF, 0x74F6FF, p);
            graphics.fill(x, y + h + 2, x + w, y + h + 4, chgCol);
        }
    }

    private static void drawRivet(GuiGraphics graphics, int rx, int y, int h,
                                  boolean intact, int snapTicks, float alpha) {
        int aByte = toByte(alpha);
        if (snapTicks > 0) {
            float sp = snapTicks / (float) SNAP_DURATION;
            int sa = toByte(alpha * sp);
            int spread = Math.round((1.0F - sp) * 7.0F) + 2;
            graphics.fill(rx - spread, y + h / 2 - 1, rx + spread + 1, y + h / 2 + 1, (sa << 24) | 0xFFF4CC);
            graphics.fill(rx - 1, y - spread - 1, rx + 2, y + h + spread + 1, (sa << 24) | 0x9EF8FF);
            return;
        }
        if (intact) {
            graphics.fill(rx - 1, y - 2, rx + 2, y + h + 2, (aByte << 24) | 0xA8823A);
            graphics.fill(rx, y - 1, rx + 1, y + h + 1, (aByte << 24) | 0xFFE69E);
        } else {
            graphics.fill(rx, y, rx + 1, y + h, (toByte(0.75F * alpha) << 24) | 0x383E54);
            graphics.fill(rx - 1, y - 1, rx + 2, y + 1, (toByte(0.65F * alpha) << 24) | 0x565C74);
        }
    }

    private static int lerpRgb(int c0, int c1, float t) {
        float k = Mth.clamp(t, 0.0F, 1.0F);
        int r = Math.round(((c0 >> 16) & 0xFF) * (1.0F - k) + ((c1 >> 16) & 0xFF) * k);
        int g = Math.round(((c0 >> 8) & 0xFF) * (1.0F - k) + ((c1 >> 8) & 0xFF) * k);
        int b = Math.round((c0 & 0xFF) * (1.0F - k) + (c1 & 0xFF) * k);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int toByte(float f) {
        return Mth.clamp(Math.round(f * 255.0F), 0, 255);
    }
}
