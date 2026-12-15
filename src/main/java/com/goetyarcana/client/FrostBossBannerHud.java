package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.BlizzardWeatherFX;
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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 「凛冬霜巫（Rimecaster Lich）」专属寒铁冰晶顶部动态血条 HUD + 暴风雪边缘冻雾提示。
 * <ul>
 *   <li>进场过场（36 ticks）：称号浮现 → 血条从中央结冰铺开 → 冰盾蓝壳咔嚓扣合锁血；</li>
 *   <li>冰盾存续态：主血条呈冻结暗蓝锁死态，覆从左到右缩减的半透明冰盾条；受非寒冰击打时边框爆闪微震；</li>
 *   <li>破盾瞬间：触发 32 枚双色 HUD 碎冰片从血条炸裂下坠动画，主血条解冻高光；</li>
 *   <li>死亡过场：血条闪烁过载青芒后平缓退场。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FrostBossBannerHud implements IGuiOverlay {

    private static final int INTRO_DURATION = 36;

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
    private static int ttlTicks = 0;

    private static boolean introPlaying = false;
    private static int introAge = 0;
    private static int deflectShakeTicks = 0;
    private static int shatterFlashTicks = 0;
    private static int hudTicks = 0;

    private static final List<HudShard> HUD_SHARDS = new ArrayList<>();

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "frost_boss_banner",
                new FrostBossBannerHud());
    }

    public static void updateBanner(int entityId, float hp, float shield,
                                    boolean hasShield, boolean showIntro, boolean isDying, int ttl) {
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
        ttlTicks = Math.min(200, ttl);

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
                s.vy += 0.25F;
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
        ttlTicks = 0;
        introPlaying = false;
        introAge = 0;
        deflectShakeTicks = 0;
        shatterFlashTicks = 0;
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
        }
    }

    private static void spawnHudBreakShards() {
        synchronized (HUD_SHARDS) {
            HUD_SHARDS.clear();
            for (int i = 0; i < 32; i++) {
                float u = (i / 31.0F) - 0.5F;
                int rgb = (i % 2 == 0) ? 0xB8F6FF : 0xF2FFFF;
                HUD_SHARDS.add(new HudShard(
                        u * 196.0F,
                        0.0F,
                        u * 4.8F + ((i % 3) - 1) * 0.85F,
                        -1.6F - (i % 5) * 0.65F,
                        22 + (i % 8),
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

        // 2. 凛冬霜巫专属动态进场血条（Y=104 彻底避让 6 行满载 Boss 版 Jade 与第一条原版 BossBar）
        if (ttlTicks <= 0 || trackedEntityId < 0) {
            return;
        }

        float introT = introPlaying ? Mth.clamp((introAge + partialTick) / INTRO_DURATION, 0.0F, 1.0F) : 1.0F;
        float barExpand = Mth.clamp((introT - 0.22F) / 0.45F, 0.0F, 1.0F);
        float shieldClampT = Mth.clamp((introT - 0.65F) / 0.35F, 0.0F, 1.0F);

        int fullW = 204;
        int curW = Math.max(8, (int) (fullW * easeOutCubic(barExpand)));
        int barH = 9;
        int cx = screenWidth / 2;
        int shakeX = deflectShakeTicks > 0 ? ((deflectShakeTicks % 2 == 0) ? 2 : -2) : 0;
        int baseY = 104;
        int left = cx - curW / 2 + shakeX;
        int right = left + curW;

        float fadeAlpha = dyingState ? Mth.clamp(ttlTicks / 25.0F, 0.15F, 1.0F) : 1.0F;
        int aMask = ((int) (fadeAlpha * 255.0F)) << 24;

        // 标题浮现
        float titleAlpha = Mth.clamp(introT / 0.35F, 0.0F, 1.0F) * fadeAlpha;
        int titleOffsetY = (int) ((1.0F - Mth.clamp(introT / 0.35F, 0.0F, 1.0F)) * -5.0F);
        Component title = Component.translatable("hud.goetyarcana.rimecaster_lich.title");
        int titleCol = (((int) (titleAlpha * 255.0F)) << 24) | (shieldActive ? 0x9EEFFF : 0xD8F8FF);
        graphics.drawCenteredString(mc.font, title, cx + shakeX, baseY - 12 + titleOffsetY, titleCol);

        if (barExpand <= 0.02F) {
            return;
        }

        // 寒铁外框与六棱端饰
        graphics.fill(left - 3, baseY - 3, right + 3, baseY + barH + 3, aMask | 0x09111E);
        int rimColor = deflectShakeTicks > 0 ? (aMask | 0xFFFFFF) : (shieldActive ? (aMask | 0x76D8FF) : (aMask | 0x4E7299));
        graphics.fill(left - 2, baseY - 2, right + 2, baseY - 1, rimColor);
        graphics.fill(left - 2, baseY + barH + 1, right + 2, baseY + barH + 2, rimColor);
        graphics.fill(left - 2, baseY - 1, left - 1, baseY + barH + 1, rimColor);
        graphics.fill(right + 1, baseY - 1, right + 2, baseY + barH + 1, rimColor);
        // 左右棱晶尖角装饰
        graphics.fill(left - 5, baseY + 2, left - 2, baseY + barH - 2, aMask | 0x8CE8FF);
        graphics.fill(right + 2, baseY + 2, right + 5, baseY + barH - 2, aMask | 0x8CE8FF);

        // 底槽
        graphics.fill(left, baseY, right, baseY + barH, aMask | 0x050912);

        // 扣血拖尾与主体血条
        int trailW = (int) (curW * Mth.clamp(trailHpRatio, 0.0F, 1.0F));
        int fillW = (int) (curW * Mth.clamp(hpRatio, 0.0F, 1.0F));
        if (trailW > fillW) {
            graphics.fill(left, baseY + 1, left + trailW, baseY + barH - 1, aMask | 0xCFF8FF);
        }
        if (fillW > 0) {
            int topCol = shieldActive ? (aMask | 0x295980) : (aMask | 0x4CE0FF);
            int botCol = shieldActive ? (aMask | 0x16324E) : (aMask | 0x1B5CB8);
            graphics.fillGradient(left, baseY + 1, left + fillW, baseY + barH - 1, topCol, botCol);
        }

        // 25%/50%/75% 寒铁铆钉刻度
        for (int m = 1; m <= 3; m++) {
            int mx = left + (curW * m) / 4;
            graphics.fill(mx, baseY, mx + 1, baseY + barH, aMask | 0x10223A);
        }

        // 冰盾半透明锁血外壳覆盖层（从左到右真实缩减 + 右侧冰白切口高光）
        if (shieldActive && shieldRatio > 0.001F) {
            int sw = Math.max(2, (int) (curW * shieldRatio * easeOutCubic(shieldClampT)));
            int sLeft = left;
            int sRight = Math.min(right, sLeft + sw);
            int sAlpha = deflectShakeTicks > 0 ? 0xCC : 0x86;
            graphics.fill(sLeft, baseY - 1, sRight, baseY + barH + 1, (sAlpha << 24) | 0x70E8FF);
            graphics.fill(sLeft, baseY - 1, sRight, baseY, aMask | 0xE6FFFF);
            graphics.fill(sLeft, baseY + barH, sRight, baseY + barH + 1, aMask | 0xA8F2FF);
            graphics.fill(Math.max(sLeft, sRight - 2), baseY - 1, sRight, baseY + barH + 1, aMask | 0xFFFFFF);

            if (!introPlaying) {
                Component shieldHint = Component.translatable("hud.goetyarcana.rimecaster_lich.shield");
                int hintCol = (deflectShakeTicks > 0 ? 0xFFFFFF : 0x8DE6FF) | (((int) (fadeAlpha * 215.0F)) << 24);
                graphics.drawCenteredString(mc.font, shieldHint, cx + shakeX, baseY + barH + 5, hintCol);
            }
        } else if (shatterFlashTicks > 0) {
            int fAlpha = (int) (shatterFlashTicks / 18.0F * 180.0F);
            graphics.fill(left - 2, baseY - 2, right + 2, baseY + barH + 2, (fAlpha << 24) | 0xE8FFFF);
        }

        // 破盾炸裂 2D 冰晶碎片动画（青白双色）
        synchronized (HUD_SHARDS) {
            for (HudShard s : HUD_SHARDS) {
                float p = 1.0F - (s.age / (float) s.life);
                int sa = ((int) (p * 255.0F)) << 24;
                int sx = (int) (cx + s.x);
                int sy = (int) (baseY + barH * 0.5F + s.y);
                graphics.fill(sx - 1, sy - 1, sx + 2, sy + 2, sa | s.rgb);
            }
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }
}
