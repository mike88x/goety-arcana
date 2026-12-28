package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.BlizzardWeatherFX;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 「凛冬霜巫（Rimecaster Lich）」V1.5 专属寒铁冰冠雕花顶部血条 HUD + 暴风雪边缘冻雾提示。
 * <ul>
 *   <li>采用 256×128 定制寒铁冰棘雕花图集（{@code textures/gui/frost_boss_bar.png}），含双翼端饰、三叉极冰王冠与标题渐隐铭牌；</li>
 *   <li>进场过场（40 ticks）：王冠点亮与铭牌浮现 → 雕花双翼自中央对称滑开 → 裂冰护盾从左向右扣合锁血；</li>
 *   <li>存续期与二阶段：每 2.5s 掠过斜向寒霜扫光，二阶段切换为电冰觉醒王冠与脉动炽冰血条；</li>
 *   <li>破盾瞬间：触发 40 枚三色菱形 HUD 碎冰片炸裂下坠与全框冰白瞬闪；</li>
 *   <li>死亡过场：血条平缓淡出，严防死后延迟包诈尸。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FrostBossBannerHud implements IGuiOverlay {

    private static final int INTRO_DURATION = 40;
    private static final int ATLAS_W = 256;
    private static final int ATLAS_H = 128;

    private static final ResourceLocation BAR_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/frost_boss_bar.png");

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
    private static float trailHpRatio = 1.0F;
    private static float shieldRatio = 1.0F;
    private static boolean shieldActive = false;
    private static boolean prevShieldActive = false;
    private static boolean dyingState = false;
    private static boolean phase2State = false;
    private static boolean ascendingState = false;
    private static float actionProgress = 0.0F;
    private static int ttlTicks = 0;

    private static boolean introPlaying = false;
    private static int introAge = 0;
    private static int deflectShakeTicks = 0;
    private static int shatterFlashTicks = 0;
    private static boolean dyingShatterFired = false;
    private static int hudTicks = 0;

    private static final List<HudShard> HUD_SHARDS = new ArrayList<>();

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "frost_boss_banner",
                new FrostBossBannerHud());
    }

    /** 兼容旧版 7 参数入口（默认一阶段外观）。 */
    public static void updateBanner(int entityId, float hp, float shield,
                                    boolean hasShield, boolean showIntro, boolean isDying, int ttl) {
        updateBanner(entityId, hp, shield, hasShield, showIntro, isDying, false, ttl);
    }

    /** V1.5 同步入口（向后兼容 8 参数）。 */
    public static void updateBanner(int entityId, float hp, float shield,
                                    boolean hasShield, boolean showIntro, boolean isDying,
                                    boolean isPhase2, int ttl) {
        updateBanner(entityId, hp, shield, hasShield, showIntro, isDying, isPhase2, ttl, false, 0.0F);
    }

    /** V1.6 完整同步入口（含二阶段飞升无敌态与演出进度）。 */
    public static void updateBanner(int entityId, float hp, float shield,
                                    boolean hasShield, boolean showIntro, boolean isDying,
                                    boolean isPhase2, int ttl, boolean isAscending, float progress) {
        if (ttl <= 0) {
            if (entityId == trackedEntityId || entityId < 0) {
                clear();
            }
            return;
        }
        boolean switched = (entityId != trackedEntityId);
        // 若当前实体已进入死亡退场，则忽略非死亡态延迟包，防止死后误刷二阶段盾诈尸
        if (!switched && dyingState && !isDying) {
            ttlTicks = Math.min(ttlTicks, ttl);
            return;
        }
        float clampedHp = isDying ? 0.0F : Mth.clamp(hp, 0.0F, 1.0F);
        boolean effectiveShield = hasShield && !isDying;
        float clampedShield = effectiveShield ? Mth.clamp(shield, 0.0F, 1.0F) : 0.0F;

        if (switched) {
            trackedEntityId = entityId;
            trailHpRatio = clampedHp;
            prevShieldActive = effectiveShield;
            introPlaying = !isDying;
            introAge = 0;
            deflectShakeTicks = 0;
            shatterFlashTicks = 0;
            dyingShatterFired = false;
        } else if (prevShieldActive && !effectiveShield && !isDying) {
            shatterFlashTicks = 18;
            spawnHudBreakShards();
        }
        prevShieldActive = effectiveShield;
        hpRatio = clampedHp;
        if (clampedHp > trailHpRatio) {
            trailHpRatio = clampedHp;
        }
        shieldRatio = clampedShield;
        shieldActive = effectiveShield;
        dyingState = isDying;
        phase2State = isPhase2;
        ascendingState = isAscending && !isDying;
        actionProgress = Mth.clamp(progress, 0.0F, 1.0F);
        ttlTicks = Math.min(200, ttl);
        if (dyingState && !dyingShatterFired && actionProgress >= 0.94F) {
            dyingShatterFired = true;
            shatterFlashTicks = 14;
            spawnHudFinaleShards();
        }

        if (showIntro && !introPlaying && !isDying) {
            introPlaying = true;
            introAge = 0;
        }
    }

    public static void notifyShieldDeflect() {
        deflectShakeTicks = 10;
    }

    public static void tickClient() {
        hudTicks++;
        if (ttlTicks > 0 && --ttlTicks <= 0) {
            clear();
            return;
        }
        if (introPlaying) {
            if (++introAge >= INTRO_DURATION) {
                introPlaying = false;
            }
        }
        if (trailHpRatio > hpRatio) {
            trailHpRatio = Math.max(hpRatio, trailHpRatio - Math.max(0.004F, (trailHpRatio - hpRatio) * 0.14F));
        } else {
            trailHpRatio = hpRatio;
        }
        if (deflectShakeTicks > 0) {
            deflectShakeTicks--;
        }
        if (shatterFlashTicks > 0) {
            shatterFlashTicks--;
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
        trailHpRatio = 0.0F;
        shieldRatio = 0.0F;
        shieldActive = false;
        prevShieldActive = false;
        dyingState = false;
        phase2State = false;
        ascendingState = false;
        actionProgress = 0.0F;
        ttlTicks = 0;
        introPlaying = false;
        introAge = 0;
        deflectShakeTicks = 0;
        shatterFlashTicks = 0;
        dyingShatterFired = false;
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
        }
    }

    private static void spawnHudBreakShards() {
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
            for (int i = 0; i < 40; i++) {
                float u = (i / 39.0F) - 0.5F;
                int mod = i % 3;
                int rgb = (mod == 0) ? 0xE6FEFF : (mod == 1 ? 0x76E4FF : 0x2482D6);
                HUD_SHARDS.add(new HudShard(
                        u * 198.0F,
                        ((i % 2 == 0) ? -2.0F : 2.0F),
                        u * 5.2F + ((i % 3) - 1) * 0.9F,
                        -1.8F - (i % 6) * 0.55F,
                        24 + (i % 9),
                        rgb
                ));
            }
        }
    }

    private static void spawnHudFinaleShards() {
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
            for (int i = 0; i < 60; i++) {
                float u = (i / 59.0F) - 0.5F;
                int mod = i % 3;
                int rgb = (mod == 0) ? 0xE6FEFF : (mod == 1 ? 0x76E4FF : 0x2482D6);
                HUD_SHARDS.add(new HudShard(
                        u * 212.0F,
                        ((i % 2 == 0) ? -3.0F : 3.0F),
                        u * 6.8F + ((i % 3) - 1) * 1.1F,
                        -2.2F - (i % 7) * 0.65F,
                        28 + (i % 10),
                        rgb
                ));
            }
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        // 1. 暴风雪极轻薄边角冻雾（不影响正中视野）
        float bliz = BlizzardWeatherFX.getBlizzardAlpha();
        if (bliz > 0.04F) {
            int frostA = (int) (Mth.clamp(bliz * 52.0F, 0.0F, 52.0F));
            int col = (frostA << 24) | 0xBCEEFF;
            graphics.fillGradient(0, 0, screenWidth, 30, col, 0x00BCEEFF);
            graphics.fillGradient(0, screenHeight - 30, screenWidth, screenHeight, 0x00BCEEFF, col);
        }

        // 2. 凛冬霜巫专属寒铁冰冠顶部血条（Y=84..129，保留 Y=0..84 彻底避让 6 行满载 Jade）
        if (ttlTicks <= 0 || trackedEntityId < 0) {
            return;
        }

        float introT = introPlaying ? Mth.clamp((introAge + partialTick) / INTRO_DURATION, 0.0F, 1.0F) : 1.0F;
        float titleT = Mth.clamp(introT / 0.32F, 0.0F, 1.0F);
        float barExpand = Mth.clamp((introT - 0.20F) / 0.48F, 0.0F, 1.0F);
        float shieldClampT = Mth.clamp((introT - 0.65F) / 0.35F, 0.0F, 1.0F);

        int slotW = 200;
        int slotH = 10;
        int cx = screenWidth / 2;
        int shakeX = deflectShakeTicks > 0 ? ((deflectShakeTicks % 2 == 0) ? 2 : -2) : 0;
        int shakeY = 0;
        if (dyingState && actionProgress < 0.94F) {
            int amp = actionProgress > 0.72F ? 3 : 1;
            shakeX += ((hudTicks % 2 == 0) ? amp : -amp);
            shakeY = (((hudTicks / 2) % 2 == 0) ? 1 : -1);
        }
        int defaultBaseY = 111;
        if (OmniforgeBossBannerHud.isActive()) {
            int subTop = OmniforgeBossBannerHud.getSubBossBarTopY();
            int vanillaH = OmniforgeBossBannerHud.getLastVanillaBossBarHeight();
            if (subTop > 0) defaultBaseY = Math.max(defaultBaseY, subTop + vanillaH + 30);
        }
        int baseY = defaultBaseY + shakeY;
        int frameY = baseY - 9; // 102 + shakeY
        int slotLeft = cx - slotW / 2 + shakeX;
        int slotRight = slotLeft + slotW;

        float fadeAlpha = dyingState
                ? (actionProgress < 0.94F ? 1.0F : Mth.clamp((1.0F - actionProgress) / 0.06F, 0.0F, 1.0F))
                : 1.0F;
        if (dyingState && ttlTicks < 25) {
            fadeAlpha = Math.min(fadeAlpha, Mth.clamp(ttlTicks / 25.0F, 0.0F, 1.0F));
        }
        if (fadeAlpha <= 0.01F && HUD_SHARDS.isEmpty()) {
            return;
        }
        int aMask = ((int) (fadeAlpha * 255.0F)) << 24;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 2.1 标题渐隐暗蓝铭牌丝带 + 标题浮现
        float titleAlpha = titleT * fadeAlpha;
        if (titleAlpha > 0.02F) {
            int titleSlideY = (int) ((1.0F - titleT) * -4.0F);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, titleAlpha);
            graphics.blit(BAR_TEX, cx - 76 + shakeX, frameY - 18 + titleSlideY,
                    104, 78, 152, 14, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            Component title = Component.translatable("hud.goetyarcana.rimecaster_lich.title");
            int titleRgb = shieldActive ? 0x9EEFFF : (phase2State ? 0xC6F6FF : 0xE2FAFF);
            int titleCol = (((int) (titleAlpha * 255.0F)) << 24) | titleRgb;
            graphics.drawCenteredString(mc.font, title, cx + shakeX, frameY - 15 + titleSlideY, titleCol);
        }

        // 2.2 双翼对称滑开的主雕花框 + 内槽绘制
        int halfFrameW = (int) (128.0F * easeOutCubic(barExpand));
        int curInnerW = Math.max(0, halfFrameW - 28) * 2;
        if (curInnerW >= 4) {
            int curLeft = cx + shakeX - curInnerW / 2;
            int curRight = curLeft + curInnerW;

            // 深渊底槽贴图
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fadeAlpha);
            graphics.blit(BAR_TEX, curLeft, baseY, 0, 30, curInnerW, slotH, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            // 仅在展翼到位阶段绘制完整血条内容，避免开合过程中血量比例跳变
            float fillFade = fadeAlpha * Mth.clamp((barExpand - 0.35F) / 0.65F, 0.0F, 1.0F);
            if (fillFade > 0.02F) {
                int trailW = (int) (curInnerW * Mth.clamp(trailHpRatio, 0.0F, 1.0F));
                float finaleRemain = dyingState ? Mth.clamp(1.0F - (actionProgress / 0.94F), 0.0F, 1.0F) : 0.0F;
                int fillW = dyingState
                        ? (int) (curInnerW * finaleRemain)
                        : (int) (curInnerW * Mth.clamp(hpRatio, 0.0F, 1.0F));

                // 扣血拖尾残影（非绝唱期）
                if (!dyingState && trailW > fillW) {
                    int trailA = ((int) (fillFade * 215.0F)) << 24;
                    graphics.fill(curLeft + fillW, baseY + 1, curLeft + trailW, baseY + slotH - 1, trailA | 0xCFF8FF);
                }

                // 主血槽纹理（盾锁暗冻 / 一阶段极冰 / 二阶段与临别绝唱炽冰倒计时）
                if (fillW > 0) {
                    int barV = dyingState ? 106 : (shieldActive ? 54 : (phase2State ? 106 : 42));
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fillFade);
                    graphics.blit(BAR_TEX, curLeft, baseY, 0, barV, fillW, slotH, ATLAS_W, ATLAS_H);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }

                // 临别冰雨绝唱期或二阶段飞升期：槽内极冰过载脉冲 + 高速扫光 + 炽白切口电弧
                if (dyingState) {
                    int pulseA = (int) ((0.30F + 0.34F * Mth.sin((hudTicks + partialTick) * 0.45F)) * 255.0F * fadeAlpha);
                    if (fillW > 0) {
                        graphics.fill(curLeft, baseY + 1, curLeft + fillW, baseY + slotH - 1, (pulseA << 24) | 0xB8F6FF);
                        int finCycle = hudTicks % 18;
                        float fsp = (finCycle + partialTick) / 18.0F;
                        int sweepPos = curLeft - 28 + (int) ((fillW + 28) * fsp);
                        int clipL = Math.max(curLeft, sweepPos);
                        int clipR = Math.min(curLeft + fillW, sweepPos + 28);
                        if (clipR > clipL) {
                            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fillFade);
                            graphics.blit(BAR_TEX, clipL, baseY, 204 + (clipL - sweepPos), 106, clipR - clipL, slotH, ATLAS_W, ATLAS_H);
                            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                        }
                        int revPos = curLeft + fillW - (int) ((fillW + 28) * fsp);
                        int revL = Math.max(curLeft, revPos);
                        int revR = Math.min(curLeft + fillW, revPos + 28);
                        if (revR > revL) {
                            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fillFade * 0.85F);
                            graphics.blit(BAR_TEX, revL, baseY, 204 + (revL - revPos), 106, revR - revL, slotH, ATLAS_W, ATLAS_H);
                            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                        }
                        if (fillW >= 3 && actionProgress < 0.94F) {
                            int arcX = curLeft + fillW - 1;
                            int arcCol = ((int) (fadeAlpha * 255.0F) << 24) | 0xF4FFFF;
                            graphics.fill(arcX - 1, baseY, arcX + 1, baseY + slotH, arcCol);
                        }
                    }
                } else if (ascendingState) {
                    int ascA = (int) ((0.28F + 0.25F * Mth.sin((hudTicks + partialTick) * 0.35F)) * 255.0F * fadeAlpha);
                    graphics.fill(curLeft, baseY + 1, curRight, baseY + slotH - 1, (ascA << 24) | 0xD2FAFF);
                }

                // 每 2.5s (50 ticks) 斜向寒霜扫光，严格裁剪在已填充区域内
                int activeW = shieldActive
                        ? Math.max(fillW, (int) (curInnerW * shieldRatio * easeOutCubic(shieldClampT)))
                        : fillW;
                int cycle = hudTicks % 50;
                if (cycle < 18 && activeW > 6 && !dyingState) {
                    float sp = (cycle + partialTick) / 18.0F;
                    int sweepX = curLeft - 28 + (int) ((activeW + 28) * sp);
                    int clipL = Math.max(curLeft, sweepX);
                    int clipR = Math.min(curLeft + activeW, sweepX + 28);
                    if (clipR > clipL) {
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, fillFade * 0.90F);
                        graphics.blit(BAR_TEX, clipL, baseY,
                                204 + (clipL - sweepX), 106, clipR - clipL, slotH, ATLAS_W, ATLAS_H);
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }

                // 裂冰护盾外壳覆盖层（从右向左缩减 + 右侧交错锯齿炽白裂口）
                if (shieldActive && shieldRatio > 0.001F) {
                    int sw = Math.max(2, (int) (curInnerW * shieldRatio * easeOutCubic(shieldClampT)));
                    int sRight = Math.min(curRight, curLeft + sw);
                    float shieldBrightness = deflectShakeTicks > 0 ? 1.30F : 1.0F;
                    RenderSystem.setShaderColor(shieldBrightness, shieldBrightness, 1.0F, fadeAlpha);
                    graphics.blit(BAR_TEX, curLeft, baseY, 0, 66, sRight - curLeft, slotH, ATLAS_W, ATLAS_H);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

                    // 右侧锯齿冰裂高光
                    int jagCol = aMask | 0xF0FFFF;
                    for (int row = 0; row < slotH; row += 2) {
                        int jx = sRight - 1 - ((row / 2) % 2);
                        if (jx >= curLeft) {
                            graphics.fill(jx, baseY + row, Math.min(curRight, jx + 2), baseY + Math.min(slotH, row + 2), jagCol);
                        }
                    }

                    // 进场扣合瞬间冰白闪光
                    if (introPlaying && shieldClampT > 0.72F) {
                        float lockFlash = 1.0F - (shieldClampT - 0.72F) / 0.28F;
                        int lA = ((int) (lockFlash * 150.0F * fadeAlpha)) << 24;
                        graphics.fill(curLeft, baseY, sRight, baseY + slotH, lA | 0xD8FCFF);
                    }
                }
            }
        }

        // 2.3 主雕花框双翼对称绘制（确保左右冰棘端饰永远锐利不变形）
        if (halfFrameW > 0) {
            float rimGain = deflectShakeTicks > 0 ? 1.35F
                    : (ascendingState ? (1.15F + 0.20F * Mth.sin((hudTicks + partialTick) * 0.32F)) : 1.0F);
            RenderSystem.setShaderColor(rimGain, rimGain, 1.0F, fadeAlpha);
            graphics.blit(BAR_TEX, cx - halfFrameW + shakeX, frameY,
                    0, 0, halfFrameW, 28, ATLAS_W, ATLAS_H);
            graphics.blit(BAR_TEX, cx + shakeX, frameY,
                    ATLAS_W - halfFrameW, 0, halfFrameW, 28, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 2.4 中央三叉极冰王冠徽记（常态 / 二阶段及飞升、临别绝唱电冰脉动）
        float crownAlpha = titleT * fadeAlpha;
        if (crownAlpha > 0.02F) {
            boolean brightCrown = phase2State || ascendingState || dyingState;
            int crownU = brightCrown ? 52 : 0;
            float pulse = dyingState ? (1.0F + 0.30F * Mth.sin((hudTicks + partialTick) * 0.45F))
                    : (brightCrown ? (1.0F + 0.18F * Mth.sin((hudTicks + partialTick) * 0.22F)) : 1.0F);
            RenderSystem.setShaderColor(pulse, pulse, 1.0F, crownAlpha);
            graphics.blit(BAR_TEX, cx - 24 + shakeX, frameY - 6,
                    crownU, 78, 48, 20, ATLAS_W, ATLAS_H);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 2.5 破盾瞬间全框冰白闪光 & 护盾/绝唱提示文字（带极淡暗蓝底衬提升白天可读性）
        if (dyingState && actionProgress < 0.94F) {
            Component finaleHint = Component.translatable("hud.goetyarcana.rimecaster_lich.finale");
            drawHintWithBackdrop(mc, graphics, finaleHint, cx + shakeX, frameY + 29, 0xFFE8FCFF, fadeAlpha);
        } else if (shieldActive && shieldRatio > 0.001F && !introPlaying && !dyingState) {
            Component shieldHint = Component.translatable("hud.goetyarcana.rimecaster_lich.shield");
            int rgb = deflectShakeTicks > 0 ? 0xFFFFFF : 0x9EEFFF;
            drawHintWithBackdrop(mc, graphics, shieldHint, cx + shakeX, frameY + 29, rgb, fadeAlpha);
        } else if (shatterFlashTicks > 0) {
            int fAlpha = (int) (shatterFlashTicks / 18.0F * 190.0F * Math.max(0.25F, fadeAlpha));
            graphics.fill(slotLeft - 2, baseY - 1, slotRight + 2, baseY + slotH + 1, (fAlpha << 24) | 0xECFFFF);
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 2.6 40 枚三色菱形 HUD 冰晶碎片动画
        synchronized (HUD_SHARDS) {
            for (HudShard s : HUD_SHARDS) {
                float p = 1.0F - (s.age / (float) s.life);
                int sa = ((int) (p * 255.0F)) << 24;
                int sx = (int) (cx + s.x);
                int sy = (int) (baseY + slotH * 0.5F + s.y);
                int col = sa | s.rgb;
                graphics.fill(sx - 1, sy - 1, sx + 2, sy + 2, col);
                graphics.fill(sx, sy - 2, sx + 1, sy + 3, col);
                graphics.fill(sx - 2, sy, sx + 3, sy + 1, col);
            }
        }
    }

    private static void drawHintWithBackdrop(Minecraft mc, GuiGraphics graphics, Component text,
                                             int centerX, int y, int rgb, float fadeAlpha) {
        int textW = mc.font.width(text);
        int bgA = ((int) (0x66 * fadeAlpha)) << 24;
        graphics.fill(centerX - textW / 2 - 4, y - 1, centerX + textW / 2 + 4, y + 10, bgA | 0x061322);
        int textCol = (rgb & 0x00FFFFFF) | (((int) (fadeAlpha * 235.0F)) << 24);
        graphics.drawCenteredString(mc.font, text, centerX, y, textCol);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }
}
