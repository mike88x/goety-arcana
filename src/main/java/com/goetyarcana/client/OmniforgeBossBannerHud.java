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
 * 「万法织骸（Omniforge Revenant）」零网络包可变身 Boss 血条 HUD（512x256 图集）。
 * <p>严格对齐 OMNIFORGE_BAR_UV_MAP.json 与现网语言键，自动避让 Jade/WTHIT/TheOneProbe，零 disableBlend。</p>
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
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        AABB box = mc.player.getBoundingBox().inflate(SCAN_RADIUS);
        List<OmniforgeRevenantEntity> list = mc.level.getEntitiesOfClass(
                OmniforgeRevenantEntity.class, box, e -> e.isAlive() && !e.isRemoved());
        if (list.isEmpty()) {
            active = false;
            return;
        }
        OmniforgeRevenantEntity boss = list.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)))
                .orElse(null);
        if (boss == null) {
            active = false;
            return;
        }
        active = true;
        phase = Mth.clamp(boss.phase(), 1, 8);
        state = boss.state();
        maxHp = Math.max(1.0F, boss.getEntityData().get(OmniforgeRevenantEntity.DATA_MAX_HP));
        realHp = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_REAL_HP), 0.0F, maxHp);
        phaseMinHp = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_PHASE_MIN_HP), 0.0F, maxHp);
        adaptiveDr = Mth.clamp(boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ADAPTIVE_DR), 0.0F, 0.62F);
        hardInvuln = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_HARD_INVULN);
        weaknessMask = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_WEAKNESS_MASK);
        attackId = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ATTACK_ID);
        attackTick = boss.getEntityData().get(OmniforgeRevenantEntity.DATA_ATTACK_TICK);

        float target = Mth.clamp(realHp / maxHp, 0.0F, 1.0F);
        smoothHp = Mth.lerp(0.28F, smoothHp, target);
        if (trailHp < target) {
            trailHp = target;
        } else {
            trailHp = Math.max(target, trailHp - 0.008F);
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gg, float partialTick, int screenWidth, int screenHeight) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        float targetTop = hasTopTooltipMod() ? 52.0F : 12.0F;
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

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 1. 渐变金属绶带底板 + 动态双段称号
        gg.blit(BAR_TEX, plaqueX, plaqueY, 0, isFinalFrame ? 216 : 188, 240, 24, ATLAS_W, ATLAS_H);
        int phaseKey = isBanishing ? 0 : phase;
        Component title = Component.translatable("entity.goetyarcana.omniforge_revenant")
                .append(" · ")
                .append(Component.translatable("omniforge.goetyarcana.phase." + phaseKey));
        int textColor = isFinalFrame ? 0xFFE8A6 : 0xE4F4FF;
        gg.drawCenteredString(mc.font, title, cx, plaqueY + 8, textColor);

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

        // 3. 当前阶段下界线刻度针（防溢出的阶段锁定位置）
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

        // 5. 下排：11/11 派系弱点徽章 + 状态徽章 + 招式蓄力倒计时
        int iconY = barY + frameH + 2;
        int count = Integer.bitCount(weaknessMask & 0x7FF);
        int totalW = count * 18 + (hardInvuln ? 18 : 0) + (adaptiveDr > 0.02F ? 44 : 0);
        int ix = cx - totalW / 2;
        for (int i = 0; i < 11; i++) {
            if ((weaknessMask & (1 << i)) != 0) {
                gg.blit(BAR_TEX, ix, iconY, SPELL_UV[i][0], SPELL_UV[i][1], 16, 16, ATLAS_W, ATLAS_H);
                ix += 18;
            }
        }
        if (hardInvuln) {
            gg.blit(BAR_TEX, ix, iconY, 346, 168, 16, 16, ATLAS_W, ATLAS_H);
            ix += 18;
        }
        if (adaptiveDr > 0.02F) {
            gg.blit(BAR_TEX, ix, iconY, 364, 168, 16, 16, ATLAS_W, ATLAS_H);
            gg.drawString(mc.font, Math.round(adaptiveDr * 100.0F) + "%", ix + 18, iconY + 4, 0xFFD46A);
        }

        if (state == OmniforgeRevenantEntity.COMBAT && attackId > 0) {
            OmniforgeAttack atk = OmniforgeAttack.byId(attackId);
            if (atk != null) {
                float rem = Math.max(0.0F, (atk.windup - attackTick) / 20.0F);
                String sec = String.format(Locale.ROOT, "%.1f", rem);
                Component line = Component.translatable("omniforge.goetyarcana.attack." + atk.id, sec);
                gg.drawCenteredString(mc.font, line, cx, iconY + 19, atk.heavy ? 0xFFC86E : 0xBBEBFF);
            }
        }
    }
}
