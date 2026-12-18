package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekPhase3Visuals;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Phase 3 V20：限定精英怪「尖啸拼骸」256×128 暗金骨铁雕花血条 HUD（随拼接填满后亮出铭牌 + 破核裂合 + 击杀崩碎退场）。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShriekBossBannerHud implements IGuiOverlay {

    private static final int ATLAS_W = 256;
    private static final int ATLAS_H = 128;
    private static final ResourceLocation BAR_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/shriek_boss_bar.png");

    private static final int DEFAULT_INTRO_TICKS = 60;
    private static final int DEFAULT_DEATH_TICKS = 55;
    private static final int SNAP_DURATION = 16;
    private static final int SUBTITLE_HOLD_TICKS = 56;

    private static final class HudShard {
        float x, y, vx, vy;
        int age = 0;
        final int life;
        final int rgb;

        HudShard(float x, float y, float vx, float vy, int life, int rgb) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.rgb = rgb;
        }
    }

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
    private static int introDurationTicks = DEFAULT_INTRO_TICKS;
    private static boolean introActive = false;
    private static boolean introRivet33Snapped = false;
    private static boolean introRivet66Snapped = false;
    private static boolean introSheenFired = false;

    private static int staggerTicks = 0;
    private static int staggerDuration = 1;
    private static int phaseLockTicks = 0;
    private static int phaseLockDuration = 1;
    private static int sheenTicks = 0;

    private static boolean dyingState = false;
    private static int deathAgeTicks = 0;
    private static int deathDurationTicks = DEFAULT_DEATH_TICKS;
    private static boolean deathShardsFired = false;

    private static int subtitleHoldTicks = 0;
    private static boolean introSubtitleTriggered = false;
    private static float smoothTopOffset = -1.0F;

    private static int hudTicks = 0;
    private static Boolean topTooltipModLoaded;
    private static final List<HudShard> HUD_SHARDS = new ArrayList<>();

    private ShriekBossBannerHud() {
    }

    private static float computeTargetTopOffset(Minecraft mc, int screenHeight) {
        if (!hasTopTooltipMod() || screenHeight < 220) {
            return 0.0F;
        }
        float target = 78.0F;
        if (subtitleHoldTicks > 0) {
            target = Math.max(target, 92.0F);
        }
        if (mc != null && mc.crosshairPickEntity instanceof LivingEntity looked) {
            int effects = looked.getActiveEffects().size();
            if (effects > 0) {
                target = Math.max(target, 90.0F + Math.min(5, effects) * 11.0F);
            }
        }
        return Math.min(target, Math.max(84.0F, screenHeight * 0.36F));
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

    /** 通知 HUD 同步进入随 3D 骨架三拍拼接的进场填满演出。 */
    public static void notifyIntroAssemble(int entityId, int durationTicks) {
        if (entityId < 0) {
            return;
        }
        if (entityId != trackedEntityId) {
            trackedEntityId = entityId;
            hpRatio = 1.0F;
            displayTrailHp = 1.0F;
            prevHpRatio = 1.0F;
            shieldRatio = 0.0F;
            lineage = ShriekPhase3Visuals.LINEAGE_NONE;
            coreExposed = false;
            coreCharging = false;
            dyingState = false;
            deathAgeTicks = 0;
            deathShardsFired = false;
        }
        if (!dyingState) {
            introActive = true;
            introAgeTicks = 0;
            introDurationTicks = Math.max(24, durationTicks);
            introRivet33Snapped = false;
            introRivet66Snapped = false;
            introSheenFired = false;
            subtitleHoldTicks = 0;
            introSubtitleTriggered = false;
            ttlTicks = Math.max(ttlTicks, introDurationTicks + 40);
        }
    }

    /** 通知 HUD 播放破核硬直「中央裂开→合拢」过场。 */
    public static void notifyCoreStagger(int entityId, int durationTicks) {
        if (entityId == trackedEntityId && !dyingState && durationTicks > 0) {
            staggerDuration = Math.max(16, durationTicks);
            staggerTicks = staggerDuration;
        }
    }

    /** 通知 HUD 播放 66%/33% 锁血刻度脉动光效。 */
    public static void notifyPhaseLock(int entityId, int durationTicks) {
        if (entityId == trackedEntityId && !dyingState && durationTicks > 0) {
            phaseLockDuration = Math.max(20, durationTicks);
            phaseLockTicks = phaseLockDuration;
        }
    }

    /** 通知 HUD 进入 55t 死亡熄灭与崩碎退场演出，锁定死亡态防延迟包诈尸。 */
    public static void notifyDeathStart(int entityId, int durationTicks) {
        if (entityId < 0) {
            return;
        }
        if (trackedEntityId >= 0 && entityId != trackedEntityId) {
            return;
        }
        trackedEntityId = entityId;
        dyingState = true;
        introActive = false;
        subtitleHoldTicks = 0;
        introSubtitleTriggered = false;
        coreCharging = false;
        shieldRatio = 0.0F;
        hpRatio = 0.0F;
        displayTrailHp = Math.min(displayTrailHp, 0.08F);
        deathDurationTicks = Math.max(20, durationTicks);
        deathAgeTicks = 0;
        deathShardsFired = false;
        ttlTicks = Math.max(ttlTicks, deathDurationTicks + 14);
    }

    /** V2 增强入口：完整接收三段铆钉、献祭血统、破笼裸核与蓄力可打断提示。 */
    public static void updateBannerEx(int entityId, float hp, float shield,
                                      int bloodLineage, boolean isCoreExposed, boolean isCoreCharging,
                                      boolean showIntroBanner, int ttl) {
        if (ttl <= 0) {
            if (entityId == trackedEntityId || entityId < 0) {
                if (!dyingState && trackedEntityId >= 0 && hpRatio <= 0.02F) {
                    notifyDeathStart(trackedEntityId, 30);
                } else if (!dyingState) {
                    clear();
                }
            }
            return;
        }
        boolean switched = (entityId != trackedEntityId);
        // 死亡退场期忽略普通延迟同步包，杜绝血条诈尸复现
        if (!switched && dyingState) {
            ttlTicks = Math.max(ttlTicks, Math.min(ttl, 60));
            return;
        }
        float newHp = Mth.clamp(hp, 0.0F, 1.0F);
        if (switched) {
            trackedEntityId = entityId;
            prevHpRatio = newHp;
            displayTrailHp = newHp;
            rivetSnapTicks66 = 0;
            rivetSnapTicks33 = 0;
            staggerTicks = 0;
            phaseLockTicks = 0;
            dyingState = false;
            deathAgeTicks = 0;
            deathShardsFired = false;
        } else {
            if (prevHpRatio > 0.66F && newHp <= 0.66F) {
                rivetSnapTicks66 = SNAP_DURATION;
                sheenTicks = 18;
            }
            if (prevHpRatio > 0.33F && newHp <= 0.33F) {
                rivetSnapTicks33 = SNAP_DURATION;
                sheenTicks = 18;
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
        if (showIntroBanner && !introActive) {
            notifyIntroAssemble(entityId, DEFAULT_INTRO_TICKS);
        }
    }

    public static void tickClient() {
        hudTicks++;
        if (ttlTicks > 0) {
            ttlTicks--;
            if (ttlTicks <= 0 && !dyingState) {
                clear();
                return;
            }
        }
        if (introActive) {
            introAgeTicks++;
            float p = introAgeTicks / (float) Math.max(1, introDurationTicks);
            if (!introRivet33Snapped && p >= 0.32F) {
                introRivet33Snapped = true;
                rivetSnapTicks33 = 10;
            }
            if (!introRivet66Snapped && p >= 0.52F) {
                introRivet66Snapped = true;
                rivetSnapTicks66 = 10;
            }
            if (!introSheenFired && p >= 0.72F) {
                introSheenFired = true;
                sheenTicks = 18;
            }
            if (!introSubtitleTriggered && p >= 0.72F) {
                introSubtitleTriggered = true;
                subtitleHoldTicks = SUBTITLE_HOLD_TICKS;
            }
            if (introAgeTicks >= introDurationTicks) {
                introActive = false;
            }
        }
        if (subtitleHoldTicks > 0) {
            subtitleHoldTicks--;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getWindow() != null) {
            float targetOffset = computeTargetTopOffset(mc, mc.getWindow().getGuiScaledHeight());
            if (smoothTopOffset < 0.0F) {
                smoothTopOffset = targetOffset;
            } else {
                smoothTopOffset = Mth.lerp(0.28F, smoothTopOffset, targetOffset);
            }
        }
        if (dyingState) {
            deathAgeTicks++;
            float dp = deathAgeTicks / (float) Math.max(1, deathDurationTicks);
            if (!deathShardsFired && dp >= 0.68F) {
                deathShardsFired = true;
                spawnDeathShards();
            }
            if (deathAgeTicks >= deathDurationTicks && HUD_SHARDS.isEmpty()) {
                clear();
                return;
            }
        }
        if (staggerTicks > 0) {
            staggerTicks--;
        }
        if (phaseLockTicks > 0) {
            phaseLockTicks--;
        }
        if (sheenTicks > 0) {
            sheenTicks--;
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
        synchronized (HUD_SHARDS) {
            Iterator<HudShard> it = HUD_SHARDS.iterator();
            while (it.hasNext()) {
                HudShard s = it.next();
                s.x += s.vx;
                s.y += s.vy;
                s.vy += 0.24F;
                if (++s.age >= s.life) {
                    it.remove();
                }
            }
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
        introDurationTicks = DEFAULT_INTRO_TICKS;
        introActive = false;
        introRivet33Snapped = false;
        introRivet66Snapped = false;
        introSheenFired = false;
        subtitleHoldTicks = 0;
        introSubtitleTriggered = false;
        smoothTopOffset = -1.0F;
        staggerTicks = 0;
        phaseLockTicks = 0;
        sheenTicks = 0;
        dyingState = false;
        deathAgeTicks = 0;
        deathDurationTicks = DEFAULT_DEATH_TICKS;
        deathShardsFired = false;
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
        }
    }

    private static void spawnDeathShards() {
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
            for (int i = 0; i < 48; i++) {
                float u = (i / 47.0F) - 0.5F;
                int mod = i % 3;
                int rgb = mod == 0 ? 0xF2D488 : (mod == 1 ? 0x68EEFF : 0xC468FF);
                HUD_SHARDS.add(new HudShard(
                        u * 208.0F,
                        (i % 2 == 0) ? -3.0F : 3.0F,
                        u * 6.4F + ((i % 3) - 1) * 1.1F,
                        -2.0F - (i % 7) * 0.55F,
                        22 + (i % 10),
                        rgb
                ));
            }
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if ((ttlTicks <= 0 && !dyingState && HUD_SHARDS.isEmpty()) || (trackedEntityId < 0 && HUD_SHARDS.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        float animT = hudTicks + partialTick;
        float deathP = dyingState ? Mth.clamp((deathAgeTicks + partialTick) / Math.max(1, deathDurationTicks), 0.0F, 1.0F) : 0.0F;
        float fade = dyingState
                ? (deathP < 0.72F ? 1.0F : Mth.clamp((1.0F - deathP) / 0.28F, 0.0F, 1.0F))
                : (ttlTicks < 10 ? Mth.clamp(ttlTicks / 10.0F, 0.0F, 1.0F) : 1.0F);
        if (fade <= 0.01F && HUD_SHARDS.isEmpty()) {
            return;
        }

        String title = Component.translatable("entity.goetyarcana.shriek_amalgam").getString();
        String subtitle = Component.translatable("hud.goetyarcana.shriek_amalgam.subtitle").getString();

        // 震动偏移（破钉 / 满条开吼 / 死亡过载）
        int shakeX = 0;
        int shakeY = 0;
        int maxSnap = Math.max(rivetSnapTicks66, rivetSnapTicks33);
        if (maxSnap > 0) {
            float amp = (maxSnap / (float) SNAP_DURATION) * 2.0F;
            shakeX += Math.round(Mth.sin(animT * 2.6F) * amp);
            shakeY += Math.round(Mth.cos(animT * 3.1F) * amp * 0.5F);
        }
        if (dyingState && deathP < 0.74F) {
            float amp = deathP < 0.35F ? 2.6F : 1.2F;
            shakeX += Math.round(Mth.sin(animT * 3.7F) * amp);
            shakeY += Math.round(Mth.cos(animT * 4.3F) * amp * 0.6F);
        }

        // 检测到 Jade / WTHIT / TOP 时按准星实体当前状态行数动态平滑避让
        float targetOffset = computeTargetTopOffset(mc, screenHeight);
        if (smoothTopOffset < 0.0F) {
            smoothTopOffset = targetOffset;
        }
        int topOffset = Math.round(Mth.lerp(partialTick * 0.28F, smoothTopOffset, targetOffset));
        int cx = screenWidth / 2 + shakeX;
        int baseY = 34 + topOffset + shakeY;
        int frameY = baseY - 9;

        // 破核或死亡裂开的中央间隙
        int splitPx = 0;
        if (staggerTicks > 0) {
            float sp = 1.0F - Mth.clamp((staggerTicks - partialTick) / Math.max(1, staggerDuration), 0.0F, 1.0F);
            float splitWave = sp < 0.16F ? (sp / 0.16F) : (sp < 0.75F ? 1.0F : (1.0F - (sp - 0.75F) / 0.25F));
            splitPx = Math.round(5.0F * Mth.clamp(splitWave, 0.0F, 1.0F));
        } else if (dyingState && deathP > 0.25F) {
            splitPx = Math.round(Mth.clamp((deathP - 0.25F) / 0.50F, 0.0F, 1.0F) * 10.0F);
        }

        // 开场过场阶段计算：0..0.12 滑框；0.12..0.72 随三拍拼接填满；0.72..1.00 满格亮铭牌
        float introP = introActive ? Mth.clamp((introAgeTicks + partialTick) / Math.max(1, introDurationTicks), 0.0F, 1.0F) : 1.0F;
        float frameExpand = introActive ? easeOutCubic(Mth.clamp(introP / 0.14F, 0.0F, 1.0F)) : 1.0F;
        float fillProgress = introActive ? Mth.clamp((introP - 0.12F) / 0.60F, 0.0F, 1.0F) : 1.0F;
        float nameplateAlpha = introActive ? Mth.clamp((introP - 0.72F) / 0.20F, 0.0F, 1.0F) : 1.0F;

        float effectiveHp = dyingState ? 0.0F : hpRatio * fillProgress;
        float effectiveTrail = dyingState ? displayTrailHp * (1.0F - Math.min(1.0F, deathP * 2.5F))
                : Math.max(effectiveHp, displayTrailHp * fillProgress);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1. 渐隐铭牌丝带 + 标题 + 血统徽章（仅在开场血条填满后才亮出）
        float labelA = fade * nameplateAlpha;
        if (labelA > 0.02F) {
            int slideY = introActive ? Math.round((1.0F - nameplateAlpha) * -5.0F) : 0;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, labelA);
            graphics.blit(BAR_TEX, cx - 81, frameY - 18 + slideY, 94, 90, 162, 16, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            drawTitleWithLineageBadge(mc, graphics, cx, frameY - 14 + slideY, title, lineage, labelA);
            if (subtitleHoldTicks > 0 && !dyingState) {
                float elapsed = SUBTITLE_HOLD_TICKS - subtitleHoldTicks + partialTick;
                float subFadeIn = Mth.clamp(elapsed / 8.0F, 0.0F, 1.0F);
                float subFadeOut = Mth.clamp((SUBTITLE_HOLD_TICKS - elapsed) / 16.0F, 0.0F, 1.0F);
                float subA = fade * Math.min(subFadeIn, subFadeOut);
                if (subA > 0.02F) {
                    int subW = mc.font.width(subtitle);
                    graphics.drawString(mc.font, subtitle, cx - subW / 2, frameY - 26 + slideY,
                            (toByte(0.92F * subA) << 24) | 0xA0ECFF, true);
                }
            }
        }

        // 2. 暗金骨铁雕花主框 + 三段缝合内槽（支持开场展开 & 破核裂开）
        int halfW = Math.round(128.0F * frameExpand);
        int innerHalf = Math.max(0, halfW - 28);
        if (innerHalf >= 2 && fade > 0.01F) {
            int slotW = innerHalf * 2;
            int slotLeft = cx - innerHalf;

            // 底槽
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fade);
            if (splitPx <= 0) {
                graphics.blit(BAR_TEX, slotLeft, baseY, 100 - innerHalf, 30, slotW, 10, ATLAS_W, ATLAS_H);
            } else {
                graphics.blit(BAR_TEX, slotLeft - splitPx, baseY, 0, 30, innerHalf, 10, ATLAS_W, ATLAS_H);
                graphics.blit(BAR_TEX, cx + splitPx, baseY, 100, 30, innerHalf, 10, ATLAS_W, ATLAS_H);
            }

            // 填充血槽与锁血覆盖（仅滑开接近完成时画，避免收缩裁切突兀）
            if (frameExpand > 0.85F) {
                drawTexturedBarContent(graphics, cx, baseY, 200, 10, splitPx,
                        effectiveHp, effectiveTrail, shieldRatio,
                        coreExposed, coreCharging, phaseLockTicks > 0,
                        rivetSnapTicks66, rivetSnapTicks33, animT, fade);
            }

            // 主框双翼对称绘制
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fade);
            if (splitPx <= 0) {
                graphics.blit(BAR_TEX, cx - halfW, frameY, 0, 0, halfW, 28, ATLAS_W, ATLAS_H);
                graphics.blit(BAR_TEX, cx, frameY, 256 - halfW, 0, halfW, 28, ATLAS_W, ATLAS_H);
            } else {
                graphics.blit(BAR_TEX, cx - halfW - splitPx, frameY, 0, 0, halfW, 28, ATLAS_W, ATLAS_H);
                graphics.blit(BAR_TEX, cx + splitPx, frameY, 256 - halfW, 0, halfW, 28, ATLAS_W, ATLAS_H);
                // 破核裂隙炽白青电弧
                if (staggerTicks > 0) {
                    int slitA = toByte(fade * (0.65F + 0.35F * Mth.sin(animT * 0.8F)));
                    graphics.fill(cx - splitPx, baseY, cx + splitPx, baseY + 10, (slitA << 24) | 0x9EF8FF);
                }
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 3. 中央裂核王徽（开场随血条填满后亮出；死亡熄灭切灰核）
        if (labelA > 0.02F) {
            int crownU = dyingState ? 64 : ((coreExposed || coreCharging) ? 32 : 0);
            float crownPulse = (!dyingState && (coreExposed || coreCharging))
                    ? (0.85F + 0.15F * Mth.sin(animT * 0.38F)) : 1.0F;
            RenderSystem.setShaderColor(crownPulse, 1.0F, 1.0F, labelA);
            graphics.blit(BAR_TEX, cx - 14, frameY - 3, crownU, 108, 28, 20, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 4. 下方状态提示字（蓄力打断 / 阶段锁血无敌 / 死亡寂灭）
        if (!introActive && !dyingState && fade > 0.02F) {
            boolean showPhaseInvuln = !coreCharging && (shieldRatio > 0.005F || phaseLockTicks > 0);
            if (coreCharging) {
                String warnKey = coreExposed
                        ? "hud.goetyarcana.shriek_amalgam.core_laser"
                        : "hud.goetyarcana.shriek_amalgam.core_charging";
                String warn = Component.translatable(warnKey).getString();
                float pulse = 0.65F + 0.35F * Mth.sin(animT * 0.45F);
                int warnRgb = coreExposed ? 0xE294FF : 0xA8F6FF;
                int ww = mc.font.width(warn);
                graphics.drawString(mc.font, warn, cx - ww / 2, baseY + 18, (toByte(fade * pulse) << 24) | warnRgb, true);
            } else if (showPhaseInvuln) {
                String invulnTxt = Component.translatable("hud.goetyarcana.shriek_amalgam.phase_invuln").getString();
                float pulse = 0.68F + 0.32F * Mth.sin(animT * 0.32F);
                int iw = mc.font.width(invulnTxt);
                graphics.drawString(mc.font, invulnTxt, cx - iw / 2, baseY + 18, (toByte(fade * pulse) << 24) | 0xF2D488, true);
            }
        }

        // 5. 击杀爆碎 HUD 碎片渲染
        synchronized (HUD_SHARDS) {
            for (HudShard s : HUD_SHARDS) {
                float sa = 1.0F - (s.age / (float) Math.max(1, s.life));
                int px = cx + Math.round(s.x);
                int py = baseY + 5 + Math.round(s.y);
                int col = (toByte(sa) << 24) | s.rgb;
                graphics.fill(px - 1, py - 1, px + 2, py + 2, col);
            }
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawTexturedBarContent(GuiGraphics graphics, int cx, int y, int w, int h, int splitPx,
                                               float hp, float trailHp, float shield,
                                               boolean isCoreExposed, boolean isCoreCharging, boolean lockPulse,
                                               int snap66, int snap33, float animT, float alpha) {
        int slotLeft = cx - w / 2;
        int x33 = Math.round(w * 0.33F);
        int x66 = Math.round(w * 0.66F);
        int hpW = Math.round(w * Mth.clamp(hp, 0.0F, 1.0F));
        int trailW = Math.round(w * Mth.clamp(Math.max(hp, trailHp), 0.0F, 1.0F));

        // 1. 白光伤痕缓降尾迹
        if (trailW > hpW) {
            int trailCol = (toByte(0.72F * alpha) << 24) | 0xEAD8FF;
            if (splitPx <= 0) {
                graphics.fill(slotLeft + hpW, y, slotLeft + trailW, y + h, trailCol);
            } else {
                int leftEnd = Math.min(trailW, 100);
                if (leftEnd > hpW) {
                    graphics.fill(slotLeft - splitPx + hpW, y, slotLeft - splitPx + leftEnd, y + h, trailCol);
                }
                int rightStart = Math.max(hpW, 100);
                if (trailW > rightStart) {
                    graphics.fill(cx + splitPx + (rightStart - 100), y, cx + splitPx + (trailW - 100), y + h, trailCol);
                }
            }
        }

        // 2. 三段贴图血槽（0~33% 炽白青 | 33~66% 幽青 | 66~100% 暗渊裂紫）
        if (hpW > 0) {
            float breath = isCoreExposed ? (0.85F + 0.15F * Mth.sin(animT * 0.36F)) : 1.0F;
            RenderSystem.setShaderColor(breath, 1.0F, 1.0F, alpha);
            drawSplitBarSlice(graphics, slotLeft, cx, y, splitPx, 0, Math.min(hpW, x33), 42);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
            if (hpW > x33) {
                drawSplitBarSlice(graphics, slotLeft, cx, y, splitPx, x33, Math.min(hpW, x66), 54);
            }
            if (hpW > x66) {
                drawSplitBarSlice(graphics, slotLeft, cx, y, splitPx, x66, hpW, 66);
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 3. 扫光（满血/破钉/周期 2.8s 掠过）
        float sheenCycle = ((hudTicks % 64) + (animT - hudTicks)) / 24.0F;
        if ((sheenTicks > 0 || sheenCycle < 1.0F) && hpW > 12 && splitPx <= 0) {
            float sp = sheenTicks > 0 ? (1.0F - sheenTicks / 18.0F) : sheenCycle;
            int sx = Math.round(Mth.lerp(sp, -24.0F, hpW - 12.0F));
            int drawX = Math.max(0, sx);
            int uOff = Math.max(0, -sx);
            int drawW = Math.min(48 - uOff, hpW - drawX);
            if (drawW > 0) {
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha * 0.78F);
                graphics.blit(BAR_TEX, slotLeft + drawX, y, uOff, 90, drawW, 10, ATLAS_W, ATLAS_H);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // 4. 锁血无敌紫金斜链罩
        if (shield > 0.005F || lockPulse) {
            float lockAlpha = alpha * (0.72F + 0.28F * Mth.sin(animT * 0.28F));
            int coverW = shield > 0.005F ? Math.round(w * Mth.clamp(shield, 0.0F, 1.0F)) : w;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, lockAlpha);
            drawSplitBarSlice(graphics, slotLeft, cx, y, splitPx, 0, coverW, 78);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 5. 33% / 66% 两枚暗金缝合铆钉贴图 + 破钉爆闪
        if (!dyingState) {
            drawRivetSprite(graphics, slotLeft + x33 - (splitPx > 0 ? splitPx : 0), y, hp > 0.33F, snap33, alpha);
            drawRivetSprite(graphics, slotLeft + x66 + (splitPx > 0 ? splitPx : 0), y, hp > 0.66F, snap66, alpha);
        }

        // 6. 胸口核心蓄力警示底线
        if (isCoreCharging) {
            float p = 0.5F + 0.5F * Mth.sin(animT * 0.55F);
            int chgCol = (toByte(alpha) << 24) | lerpRgb(0xB858FF, 0x74F6FF, p);
            graphics.fill(slotLeft - splitPx, y + h + 3, cx + w / 2 + splitPx, y + h + 5, chgCol);
        }
    }

    private static void drawSplitBarSlice(GuiGraphics graphics, int slotLeft, int cx, int y, int splitPx,
                                          int startX, int endX, int texV) {
        if (endX <= startX) {
            return;
        }
        if (splitPx <= 0) {
            graphics.blit(BAR_TEX, slotLeft + startX, y, startX, texV, endX - startX, 10, ATLAS_W, ATLAS_H);
            return;
        }
        if (startX < 100) {
            int lEnd = Math.min(endX, 100);
            graphics.blit(BAR_TEX, slotLeft - splitPx + startX, y, startX, texV, lEnd - startX, 10, ATLAS_W, ATLAS_H);
        }
        if (endX > 100) {
            int rStart = Math.max(startX, 100);
            graphics.blit(BAR_TEX, cx + splitPx + (rStart - 100), y, rStart, texV, endX - rStart, 10, ATLAS_W, ATLAS_H);
        }
    }

    private static void drawRivetSprite(GuiGraphics graphics, int rx, int y,
                                        boolean intact, int snapTicks, float alpha) {
        if (snapTicks > 0) {
            float sp = snapTicks / (float) SNAP_DURATION;
            int sa = toByte(alpha * sp);
            int spread = Math.round((1.0F - sp) * 7.0F) + 2;
            graphics.fill(rx - spread, y + 4, rx + spread + 1, y + 6, (sa << 24) | 0xFFF4CC);
            graphics.fill(rx - 1, y - spread, rx + 2, y + 10 + spread, (sa << 24) | 0x9EF8FF);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(BAR_TEX, rx - 7, y - 4, intact ? 56 : 74, 90, 14, 18, ATLAS_W, ATLAS_H);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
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
