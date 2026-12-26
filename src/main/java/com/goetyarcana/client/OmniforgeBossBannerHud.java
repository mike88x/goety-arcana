package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeAttack;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 「万法织骸（Omniforge Revenant）」唯一正式可变身 Boss 血条 HUD（512x256 图集）。
 * <p>零网络包：彻底避让 Jade/WTHIT/TOP，融合无敌小锁、真实血量、50px 鎏金 DR 槽、
 * 魂系居中章节大字幕与 7 秒逆仪放逐终结紫金白闪（Boss 退场后仍自然播完）。纯原生混合渲染。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class OmniforgeBossBannerHud implements IGuiOverlay {

    private static final int ATLAS_W = 512;
    private static final int ATLAS_H = 256;
    private static final int SLOT_X = 28;
    private static final int SLOT_W = 200;
    private static final int SLOT_H = 10;
    private static final double SCAN_RADIUS = 96.0D;

    private static final ResourceLocation BAR_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/omniforge_boss_bar.png");

    // 11 枚 Goety SpellType 徽章 UV（严格对应 omniforge_boss_bar.png 2x7 矩阵）
    private static final int[][] SPELL_UV = {
            {256, 148}, {274, 148}, {292, 148}, {310, 148}, {328, 148}, {346, 148}, {364, 148},
            {256, 168}, {274, 168}, {292, 168}, {310, 168}
    };

    private static boolean active = false;
    private static int phase = 1;
    private static int state = 0;
    private static float realHp = 1500.0F;
    private static float maxHp = 1500.0F;
    private static float phaseMinHp = 1000.0F;
    private static float smoothHp = 1.0F;
    private static float trailHp = 1.0F;
    private static float adaptiveDr = 0.0F;
    private static boolean hardInvuln = false;
    private static int weaknessMask = 1;
    private static int attackId = 0;
    private static int attackTick = 0;
    private static int hudTicks = 0;
    private static float smoothTopOffset = -1.0F;
    private static Boolean topModLoaded;

    // 魂系居中章节大字幕与放逐终结全屏紫金白闪状态机（零网络包）
    private static int lastBossId = -1;
    private static int lastPhase = -1;
    private static int lastState = -1;
    private static int bannerTicks = 0;
    private static int bannerDuration = 54;
    private static Component bannerTitle = Component.empty();
    private static Component bannerSub = Component.empty();
    private static int bannerColor = 0xFFE8A6;
    private static int endFlashTicks = 0;
    private static final int END_FLASH_MAX = 26;
    private static float endFlashAlpha = 0.0F;
    // 无缝转场破茧瞬点轻量柔闪（峰值 <= 0.45F，不黑屏不挡视野）
    private static int morphFlashTicks = 0;
    private static final int MORPH_FLASH_MAX = 14;
    private static int morphFlashColor = 0xD2A0FF;
    private static float morphFlashAlpha = 0.0F;

    private OmniforgeBossBannerHud() {
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "omniforge_boss_banner",
                new OmniforgeBossBannerHud());
    }

    @Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ClientHooks {
        private ClientHooks() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                tickClient();
            }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
        }
    }

    private static void clear() {
        active = false;
        smoothTopOffset = -1.0F;
        lastBossId = -1;
        lastPhase = -1;
        lastState = -1;
        bannerTicks = 0;
        endFlashTicks = 0;
        endFlashAlpha = 0.0F;
        morphFlashTicks = 0;
        morphFlashAlpha = 0.0F;
    }

    private static void triggerBanner(Component title, Component sub, int color, int duration) {
        bannerTitle = title;
        bannerSub = sub;
        bannerColor = color;
        bannerDuration = Math.max(1, duration);
        bannerTicks = bannerDuration;
    }

    private static boolean hasTopTooltipMod() {
        if (topModLoaded == null) {
            try {
                ModList ml = ModList.get();
                topModLoaded = ml != null && (ml.isLoaded("jade") || ml.isLoaded("wthit") || ml.isLoaded("theoneprobe"));
            } catch (Throwable ignored) {
                topModLoaded = Boolean.FALSE;
            }
        }
        return topModLoaded;
    }

    private static void tickClient() {
        hudTicks++;
        if (bannerTicks > 0) {
            bannerTicks--;
        }
        if (endFlashTicks > 0) {
            endFlashTicks--;
            endFlashAlpha = Mth.clamp(0.78F * (endFlashTicks / (float) END_FLASH_MAX), 0.0F, 0.78F);
        } else if (!active) {
            endFlashAlpha = 0.0F;
        }
        if (morphFlashTicks > 0) {
            morphFlashTicks--;
            float mp = morphFlashTicks / (float) MORPH_FLASH_MAX;
            morphFlashAlpha = Mth.clamp(0.42F * mp * mp, 0.0F, 0.45F);
        } else {
            morphFlashAlpha = 0.0F;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        AABB box = mc.player.getBoundingBox().inflate(SCAN_RADIUS);
        List<OmniforgeRevenantEntity> list = mc.level.getEntitiesOfClass(
                OmniforgeRevenantEntity.class, box, e -> e.isAlive() && !e.isRemoved());
        if (list.isEmpty()) {
            // 若刚刚处于 BANISHING 状态且 Boss 实体已消失，确保终结爆闪与「逆仪放逐」大字完整播完
            if (active && lastState == OmniforgeRevenantEntity.BANISHING) {
                endFlashTicks = END_FLASH_MAX;
                endFlashAlpha = 0.78F;
                triggerBanner(
                        Component.translatable("omniforge.goetyarcana.phase.0"),
                        Component.translatable("entity.goetyarcana.omniforge_revenant"),
                        0xFFE394,
                        72
                );
            }
            active = false;
            lastBossId = -1;
            lastPhase = -1;
            lastState = -1;
            return;
        }
        OmniforgeRevenantEntity boss = list.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)))
                .orElse(null);
        if (boss == null) {
            active = false;
            return;
        }

        int bossId = boss.getId();
        int curPhase = Mth.clamp(boss.phase(), 1, 8);
        int curState = boss.state();
        int curTick = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ATTACK_TICK);

        if (bossId != lastBossId) {
            if (curState == OmniforgeRevenantEntity.INTRO) {
                triggerBanner(
                        Component.translatable("entity.goetyarcana.omniforge_revenant"),
                        Component.translatable("omniforge.goetyarcana.phase." + curPhase),
                        0xB8F0FF,
                        58
                );
            }
        } else {
            if (curPhase != lastPhase && curState != OmniforgeRevenantEntity.BANISHING) {
                morphFlashTicks = MORPH_FLASH_MAX;
                morphFlashColor = curPhase >= 8 ? 0xFF7090 : (curPhase == 5 ? 0xFFD084 : 0xCBA0FF);
                morphFlashAlpha = 0.42F;
            }
            if (curPhase != lastPhase) {
                if (curState != OmniforgeRevenantEntity.BANISHING) {
                    int bCol = curPhase >= 8 ? 0xFF9EB0 : (curPhase == 5 ? 0xFFD28E : 0xCFA8FF);
                    triggerBanner(
                            Component.translatable("omniforge.goetyarcana.phase." + curPhase),
                            Component.translatable("entity.goetyarcana.omniforge_revenant"),
                            bCol,
                            54
                    );
                }
            }
            if (curState == OmniforgeRevenantEntity.BANISHING && lastState != OmniforgeRevenantEntity.BANISHING) {
                triggerBanner(
                        Component.translatable("omniforge.goetyarcana.phase.0"),
                        Component.translatable("entity.goetyarcana.omniforge_revenant"),
                        0xFFE394,
                        72
                );
            }
        }

        // 放逐最后 16t 平滑拉起全屏紫金白闪
        if (curState == OmniforgeRevenantEntity.BANISHING) {
            if (curTick >= 124) {
                float fp = Mth.clamp((curTick - 124.0F) / 15.0F, 0.0F, 1.0F);
                endFlashAlpha = fp * fp * 0.78F;
            } else {
                endFlashAlpha = 0.0F;
            }
        } else if (endFlashTicks <= 0) {
            endFlashAlpha = 0.0F;
        }

        lastBossId = bossId;
        lastPhase = curPhase;
        lastState = curState;

        active = true;
        phase = curPhase;
        state = curState;
        maxHp = Math.max(1.0F, boss.getEntityData().get(OmniforgeRevenantEntity.DATA_MAX_HP));
        realHp = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_REAL_HP), 0.0F, maxHp);
        phaseMinHp = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_PHASE_MIN_HP), 0.0F, maxHp);
        adaptiveDr = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ADAPTIVE_DR), 0.0F, 0.62F);
        hardInvuln = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_HARD_INVULN);
        weaknessMask = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_WEAKNESS_MASK);
        attackId = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ATTACK_ID);
        attackTick = curTick;

        float target = Mth.clamp(realHp / maxHp, 0.0F, 1.0F);
        if (curState == OmniforgeRevenantEntity.INTRO) {
            // 庞大开场期间血条从空槽丝滑充能冲满（兼容旧 60t 与新 160t）
            target = Mth.clamp(curTick / 52.0F, 0.0F, 1.0F);
            smoothHp = Mth.lerp(0.22F, smoothHp, target);
            trailHp = smoothHp;
        } else {
            smoothHp = Mth.lerp(0.28F, smoothHp, target);
            if (trailHp < target) {
                trailHp = target;
            } else {
                trailHp = Math.max(target, trailHp - 0.008F);
            }
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gg, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        if (!active && bannerTicks <= 0 && endFlashAlpha <= 0.005F && morphFlashAlpha <= 0.005F) return;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (active) {
            renderBossBar(mc, gg, screenWidth);
        }
        if (morphFlashAlpha > 0.005F) {
            int ma = Mth.clamp((int) (morphFlashAlpha * 255.0F), 0, 115);
            gg.fill(0, 0, screenWidth, screenHeight, (ma << 24) | (morphFlashColor & 0xFFFFFF));
        }
        if (endFlashAlpha > 0.005F) {
            renderEndFlash(gg, screenWidth, screenHeight, endFlashAlpha);
        }
        if (bannerTicks > 0) {
            renderCenterBanner(mc, gg, screenWidth, screenHeight, partialTick);
        }
    }

    private static void renderBossBar(Minecraft mc, GuiGraphics gg, int screenWidth) {
        // 实测 Jade 指向 Boss 约占顶部 0..52px，留 58px 彻底杜绝遮挡
        float targetTop = hasTopTooltipMod() ? 58.0F : 10.0F;
        smoothTopOffset = smoothTopOffset < 0.0F ? targetTop : Mth.lerp(0.18F, smoothTopOffset, targetTop);

        boolean isBanishing = state == OmniforgeRevenantEntity.BANISHING;
        boolean isFinalFrame = phase == 8 || isBanishing;
        int frameY = isFinalFrame ? 96 : (phase == 5 ? 64 : (phase == 1 ? 0 : 32));
        int frameH = isFinalFrame ? 44 : 32;
        int slotYOff = isFinalFrame ? 18 : 12;
        int fillY = switch (phase) {
            case 2, 3 -> 24;
            case 4 -> 36;
            case 5 -> 48;
            case 6 -> 60;
            case 7 -> 72;
            case 8 -> 84;
            default -> 12;
        };

        int cx = screenWidth / 2;
        int plaqueX = cx - 120;
        int plaqueY = Math.round(smoothTopOffset);
        int barX = cx - 128;
        int barY = plaqueY + 19;
        int slotX = barX + SLOT_X;
        int slotY = barY + slotYOff;

        // 1. 渐变金属绶带底板 + 动态双段称号 + 标题栏右上无敌小锁
        gg.blit(BAR_TEX, plaqueX, plaqueY, 0, isFinalFrame ? 216 : 188, 240, 24, ATLAS_W, ATLAS_H);
        int phaseKey = isBanishing ? 0 : phase;
        Component title = Component.translatable("entity.goetyarcana.omniforge_revenant")
                .append(" · ")
                .append(Component.translatable("omniforge.goetyarcana.phase." + phaseKey));
        int textColor = isFinalFrame ? 0xFFE8A6 : 0xE4F4FF;
        float fit = Math.min(1.0F, 186.0F / Math.max(1, mc.font.width(title)));
        gg.pose().pushPose();
        gg.pose().translate(cx, plaqueY + 12, 0);
        gg.pose().scale(fit, fit, 1.0F);
        gg.drawCenteredString(mc.font, title, 0, -4, textColor);
        gg.pose().popPose();
        if (hardInvuln) {
            gg.blit(BAR_TEX, plaqueX + 216, plaqueY + 4, 346, 168, 16, 16, ATLAS_W, ATLAS_H);
        }

        // 2. 深渊空槽 + 炽红延迟条 + 阶段立体 10px 血条
        gg.blit(BAR_TEX, slotX, slotY, 256, 0, SLOT_W, SLOT_H, ATLAS_W, ATLAS_H);
        int tw = Math.round(SLOT_W * Mth.clamp(trailHp, 0.0F, 1.0F));
        if (tw > 0) {
            gg.blit(BAR_TEX, slotX, slotY, 256, 96, tw, SLOT_H, ATLAS_W, ATLAS_H);
        }
        int hw = Math.round(SLOT_W * Mth.clamp(smoothHp, 0.0F, 1.0F));
        if (hw > 0) {
            gg.blit(BAR_TEX, slotX, slotY, 256, fillY, hw, SLOT_H, ATLAS_W, ATLAS_H);
            // 动态减伤鎏金斜栅（右端压槽）
            if (adaptiveDr > 0.02F) {
                int drW = Math.min(hw, Math.max(8, Math.round(hw * adaptiveDr)));
                gg.blit(BAR_TEX, slotX + hw - drW, slotY, 256, 120, drW, SLOT_H, ATLAS_W, ATLAS_H);
            }
            // 强制无敌帧银白斜纹铁壁锁层
            if (hardInvuln) {
                gg.blit(BAR_TEX, slotX, slotY, 256, 108, hw, SLOT_H, ATLAS_W, ATLAS_H);
            }
            // 周期性扫光
            int sheenOff = (hudTicks * 4) % (SLOT_W + 60) - 30;
            int sx0 = Math.max(0, sheenOff);
            int sw = Math.min(hw, sheenOff + 48) - sx0;
            if (sw > 0 && !isBanishing) {
                gg.blit(BAR_TEX, slotX + sx0, slotY, 256 + Math.min(150, sx0), 132, Math.min(sw, 50), SLOT_H, ATLAS_W, ATLAS_H);
            }
        }

        // 3. 当前阶段下界线刻度针
        if (phase < 8 && phaseMinHp > 1.0F) {
            int tickX = slotX + Math.round(SLOT_W * (phaseMinHp / maxHp)) - 1;
            gg.blit(BAR_TEX, tickX, slotY - 1, 276, 192, 3, 12, ATLAS_W, ATLAS_H);
        }

        // 4. 精雕外框 + 全 8 阶段专属动态端翼 + 双极顶层缝合扣 + 放逐螺旋锁链覆盖层
        gg.blit(BAR_TEX, barX, barY, 0, frameY, 256, frameH, ATLAS_W, ATLAS_H);
        if (!isBanishing) {
            switch (phase) {
                case 2 -> {
                    gg.blit(BAR_TEX, barX, barY + 1, 284, 192, 32, 30, ATLAS_W, ATLAS_H);
                    gg.blit(BAR_TEX, barX + 224, barY + 1, 316, 192, 32, 30, ATLAS_W, ATLAS_H);
                }
                case 3 -> {
                    gg.blit(BAR_TEX, barX, barY + 1, 348, 192, 32, 30, ATLAS_W, ATLAS_H);
                    gg.blit(BAR_TEX, barX + 224, barY + 1, 380, 192, 32, 30, ATLAS_W, ATLAS_H);
                }
                case 4 -> {
                    gg.blit(BAR_TEX, barX, barY + 1, 412, 192, 32, 30, ATLAS_W, ATLAS_H);
                    gg.blit(BAR_TEX, barX + 224, barY + 1, 444, 192, 32, 30, ATLAS_W, ATLAS_H);
                }
                case 6 -> {
                    gg.blit(BAR_TEX, barX, barY + 1, 476, 192, 32, 30, ATLAS_W, ATLAS_H);
                    gg.blit(BAR_TEX, barX + 224, barY + 1, 284, 224, 32, 30, ATLAS_W, ATLAS_H);
                }
                case 7 -> {
                    gg.blit(BAR_TEX, barX, barY + 1, 316, 224, 32, 30, ATLAS_W, ATLAS_H);
                    gg.blit(BAR_TEX, barX + 224, barY + 1, 348, 224, 32, 30, ATLAS_W, ATLAS_H);
                }
                default -> { }
            }
        }
        if (phase >= 4 && phase <= 7 && !isBanishing) {
            gg.blit(BAR_TEX, barX + 120, barY + 1, 256, 192, 16, 32, ATLAS_W, ATLAS_H);
        }
        if (isBanishing) {
            gg.blit(BAR_TEX, barX, barY, 0, 140, 256, 44, ATLAS_W, ATLAS_H);
        }

        // 5. 下排信息大一统：左真实血量 / 中 11 派系弱点徽章 / 右盾牌+50px高对比DR槽 / 下方招式倒计时
        if (!isBanishing) {
            int rowY = barY + frameH + 2;
            // 左：真实血量（突破原版 1024 属性上限显示）
            String hpText = Mth.ceil(realHp) + " / " + Math.round(maxHp);
            gg.drawString(mc.font, hpText, slotX, rowY + 4, 0xD4ECFF, true);

            // 右：盾牌图标 + 50px 鎏金 DR 槽 + 百分比
            int drBarX = slotX + SLOT_W - 52;
            int drBarY = rowY + 3;
            gg.blit(BAR_TEX, drBarX - 18, rowY, 364, 168, 16, 16, ATLAS_W, ATLAS_H);
            gg.fill(drBarX - 1, drBarY - 1, drBarX + 51, drBarY + 11, 0xD8120C22);
            gg.fill(drBarX, drBarY, drBarX + 50, drBarY + 10, 0xFF201830);
            int drFill = Math.round(50.0F * (adaptiveDr / 0.62F));
            if (drFill > 0) {
                gg.blit(BAR_TEX, drBarX, drBarY, 256, 120, drFill, 10, ATLAS_W, ATLAS_H);
            }
            String drPct = Math.round(adaptiveDr * 100.0F) + "%";
            gg.drawCenteredString(mc.font, drPct, drBarX + 25, drBarY + 1, 0xFFEBA8);

            // 中：11/11 派系弱点徽章（超过 2 枚自动下移避免挤碰左右）
            int count = Integer.bitCount(weaknessMask & 0x7FF);
            int badgeY = count > 2 ? rowY + 17 : rowY;
            int ix = cx - (count * 18) / 2;
            for (int i = 0; i < 11; i++) {
                if ((weaknessMask & (1 << i)) != 0) {
                    gg.blit(BAR_TEX, ix, badgeY, SPELL_UV[i][0], SPELL_UV[i][1], 16, 16, ATLAS_W, ATLAS_H);
                    ix += 18;
                }
            }

            if (state == OmniforgeRevenantEntity.COMBAT && attackId > 0) {
                OmniforgeAttack atk = OmniforgeAttack.byId(attackId);
                if (atk != null) {
                    float rem = Math.max(0.0F, (atk.windup - attackTick) / 20.0F);
                    String sec = String.format(Locale.ROOT, "%.1f", rem);
                    Component line = Component.translatable("omniforge.goetyarcana.attack." + atk.id, sec);
                    int atkY = badgeY + 19;
                    int atkColor = atk.heavy
                            ? ((hudTicks % 6 < 3) ? 0xFFE8A0 : 0xFF9C46)
                            : 0xD8F2FF;
                    gg.drawCenteredString(mc.font, line, cx, atkY, atkColor);
                }
            }
        }
    }

    private static void renderEndFlash(GuiGraphics gg, int sw, int sh, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 200);
        int coreA = Mth.clamp((int) (alpha * 180.0F), 0, 150);
        // 紫金柔光全屏爆闪
        gg.fill(0, 0, sw, sh, (a << 24) | 0xE6C4FF);
        int band = Math.max(8, (int) (sh * 0.28F));
        gg.fill(0, sh / 2 - band, sw, sh / 2 + band, (coreA << 24) | 0xFFF2D4);
    }

    private static void renderCenterBanner(Minecraft mc, GuiGraphics gg, int sw, int sh, float partialTick) {
        float life = 1.0F - Mth.clamp((bannerTicks - partialTick) / (float) bannerDuration, 0.0F, 1.0F);
        float env;
        if (life < 0.16F) {
            env = life / 0.16F;
        } else if (life > 0.72F) {
            env = (1.0F - life) / 0.28F;
        } else {
            env = 1.0F;
        }
        env = Mth.clamp(env, 0.0F, 1.0F);
        if (env <= 0.01F) return;

        int cx = sw / 2;
        int cy = (int) (sh * 0.40F);
        int halfW = Math.min(sw / 2 - 20, 190);
        int halfH = 28;

        // 深紫渐变半透明横幅底带（14 级水平平滑柔淡，告别阶梯竖纹）
        for (int i = 0; i < 14; i++) {
            int pad = i * 10;
            int ba = Mth.clamp((int) (env * 12.0F), 0, 18);
            gg.fill(cx - halfW + pad, cy - halfH, cx + halfW - pad, cy + halfH, (ba << 24) | 0x160C28);
        }
        // 上下细鎏金分割线（随出现动画向外展开）
        int lineHalf = Math.round(halfW * (0.45F + 0.55F * env));
        int lineA = Mth.clamp((int) (env * 220.0F), 0, 255);
        int lineCol = (lineA << 24) | (bannerColor & 0xFFFFFF);
        gg.fill(cx - lineHalf, cy - halfH, cx + lineHalf, cy - halfH + 1, lineCol);
        gg.fill(cx - lineHalf, cy + halfH - 1, cx + lineHalf, cy + halfH, lineCol);

        int textA = Mth.clamp((int) (env * 255.0F), 4, 255);
        int titleCol = (textA << 24) | (bannerColor & 0xFFFFFF);
        int subCol = (Mth.clamp((int) (env * 215.0F), 4, 255) << 24) | 0xDCD6F0;

        gg.pose().pushPose();
        gg.pose().translate(cx, cy - 8, 0);
        gg.pose().scale(1.85F, 1.85F, 1.0F);
        gg.drawCenteredString(mc.font, bannerTitle, 0, -4, titleCol);
        gg.pose().popPose();

        gg.drawCenteredString(mc.font, bannerSub, cx, cy + 12, subCol);
    }
}
