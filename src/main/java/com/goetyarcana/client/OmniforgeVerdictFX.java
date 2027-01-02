package com.goetyarcana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Goety Arcana — V6.1「终焉裁定」纯客户端视觉 / HUD / 音效控制器
 * - 1~7 层：Boss 血条下方 11 枚极简暗金律法刻痕 + 金石刻铭音 / 解缚碎裂音
 * - 8~9 层：屏幕四角破碎古金律纹低频呼吸（中央视野 75%+ 完全通透）
 * - 10 层：血条变名「万法织骸 · 终焉裁定者」+ 审讯钟鸣 + 「汝之罪，已无可赦。」
 * - 11 层：锁定 15 tick 处决演出（十一道暗金光楔合拢 + 夺权断钟 + 「吾曾容许你窃取神权，却未曾赐予你永生。」）
 *
 * 兼容双通道同步：
 *   1) 读取玩家 PersistentData：goetyarcana.verdict_stacks / goetyarcana.verdict_exec_ticks
 *   2) 供网络包直接调用静态方法 OmniforgeVerdictFX.sync(stacks, execTicks)
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class OmniforgeVerdictFX {
    private static final ResourceLocation HUD_TEX =
            new ResourceLocation("goetyarcana", "textures/gui/omniforge_verdict_hud.png");
    private static final SoundEvent SFX_STACK =
            SoundEvent.createVariableRangeEvent(new ResourceLocation("goetyarcana", "verdict_stack"));
    private static final SoundEvent SFX_CLEANSE =
            SoundEvent.createVariableRangeEvent(new ResourceLocation("goetyarcana", "verdict_cleanse"));
    private static final SoundEvent SFX_WARN_10 =
            SoundEvent.createVariableRangeEvent(new ResourceLocation("goetyarcana", "verdict_warn_10"));
    private static final SoundEvent SFX_EXECUTE_11 =
            SoundEvent.createVariableRangeEvent(new ResourceLocation("goetyarcana", "verdict_execute_11"));

    private static final String KEY_STACKS = "goetyarcana.verdict_stacks";
    private static final String KEY_EXEC = "goetyarcana.verdict_exec_ticks";
    private static final int EXEC_DURATION = 15;
    private static final int EXEC_LINGER = 30; // 含死后短暂余韵淡出

    private static int stacks = 0;
    private static int packetStacks = -1;
    private static int packetAge = 0;
    private static boolean execLocked = false;
    private static int execAge = 0;
    private static int warn10Ticks = 0;
    private static int cleanseTicks = 0;
    private static int cleanseIndex = -1;
    private static int flashTicks = 0;
    private static int flashIndex = -1;
    private static int uiTick = 0;
    private static boolean renderedFromBossBar = false;
    private static ResourceKey<Level> lastDimension = null;

    private OmniforgeVerdictFX() {}

    public static void sync(int newStacks, int execTicks) {
        packetStacks = Mth.clamp(newStacks, 0, 11);
        packetAge = 0;
        applyState(packetStacks, execTicks);
    }

    public static void clear() {
        stacks = 0;
        packetStacks = -1;
        execLocked = false;
        execAge = 0;
        warn10Ticks = 0;
        cleanseTicks = 0;
        cleanseIndex = -1;
        flashTicks = 0;
        flashIndex = -1;
        lastDimension = null;
    }

    public static int getStacks() {
        return stacks;
    }

    public static boolean isExecuteLocked() {
        return execLocked;
    }

    public static boolean isArbiterTitleActive() {
        return stacks >= 10 || execLocked || warn10Ticks > 0;
    }

    private static void applyState(int next, int execTicks) {
        Minecraft mc = Minecraft.getInstance();
        int prev = stacks;
        next = Mth.clamp(next, 0, 11);
        if (execLocked && next < 11 && next > 0) {
            // 11 层一旦锁定不可撤销（仅允许清零/终战结束）
            return;
        }
        stacks = next;
        if (next == 0) {
            execLocked = false;
            execAge = 0;
            warn10Ticks = 0;
            return;
        }
        if (next > prev && mc.level != null && mc.player != null) {
            if (next >= 11 && !execLocked) {
                execLocked = true;
                execAge = Math.max(0, execTicks);
                warn10Ticks = 0;
                mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                        SFX_EXECUTE_11, SoundSource.HOSTILE, 0.96F, 1.0F, false);
            } else if (next == 10 && prev < 10) {
                warn10Ticks = 68;
                flashTicks = 12;
                flashIndex = 9;
                mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                        SFX_WARN_10, SoundSource.HOSTILE, 0.90F, 1.0F, false);
            } else if (next < 10) {
                flashTicks = 10;
                flashIndex = next - 1;
                mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                        SFX_STACK, SoundSource.HOSTILE, 0.78F, 0.94F + next * 0.02F, false);
            }
        } else if (next < prev && !execLocked && mc.level != null && mc.player != null) {
            cleanseTicks = 12;
            cleanseIndex = prev - 1;
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    SFX_CLEANSE, SoundSource.PLAYERS, 0.80F, 1.0F, false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        ResourceKey<Level> dim = mc.level.dimension();
        if (lastDimension != null && !lastDimension.equals(dim)) {
            clear();
        }
        lastDimension = dim;
        uiTick++;

        int nbtStacks = mc.player.getPersistentData().getInt(KEY_STACKS);
        int nbtExec = mc.player.getPersistentData().getInt(KEY_EXEC);
        if (packetStacks >= 0 && ++packetAge < 40) {
            applyState(packetStacks, nbtExec);
        } else {
            packetStacks = -1;
            applyState(nbtStacks, nbtExec);
        }
        if (warn10Ticks > 0) warn10Ticks--;
        if (cleanseTicks > 0) cleanseTicks--;
        if (flashTicks > 0) flashTicks--;
        if (execLocked && ++execAge >= EXEC_LINGER) {
            execLocked = false;
            execAge = 0;
        }
    }

    /** 由 OmniforgeBossBannerHud 在血条下方直接调用，紧随弱点与招式倒计时下方不重叠。 */
    public static void renderMeterFromBossBar(GuiGraphics gg, Minecraft mc, int cx, int y) {
        if (stacks <= 0 && !execLocked) return;
        renderedFromBossBar = true;
        renderMeter(gg, mc.font, cx, y);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            renderedFromBossBar = false;
            return;
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float pt = event.getPartialTick();
        GuiGraphics gg = event.getGuiGraphics();

        if (!renderedFromBossBar && (stacks > 0 || execLocked)) {
            renderMeter(gg, mc.font, sw / 2, 16);
        }
        renderedFromBossBar = false;

        if (stacks >= 8 || execLocked || warn10Ticks > 0) {
            boolean critical = stacks >= 10 || execLocked || warn10Ticks > 0;
            float pulse = 0.48F + 0.24F * Mth.sin((uiTick + pt) * (critical ? 0.26F : 0.11F));
            renderCornerSigils(gg, sw, sh, critical, execLocked ? 0.92F : pulse);
        }
        if (execLocked) {
            renderExecuteOverlay(gg, mc.font, sw, sh, execAge + pt);
        } else if (warn10Ticks > 0) {
            renderWarn10Banner(gg, mc.font, sw, sh, warn10Ticks - pt);
        }
    }

    private static void renderMeter(GuiGraphics gg, Font font, int cx, int y) {
        int totalW = 11 * 13;
        int startX = cx - totalW / 2 - 12;
        for (int i = 0; i < 11; i++) {
            int ix = startX + i * 13;
            int iy = y;
            int iconU = 0;
            if (execLocked || stacks >= 11) {
                iconU = 64; // 锁死白金绯纹
            } else if (i < stacks) {
                iconU = stacks >= 10 ? 48 : (stacks >= 8 ? 32 : 16);
            } else if (cleanseTicks > 0 && i == cleanseIndex) {
                iconU = 80; // 碎裂解缚
                iy += Math.round((12 - cleanseTicks) * 0.4F);
            }
            if (stacks == 10 && i == 10) {
                // 最后一口气：第 11 格高频红金颤动
                ix += (uiTick % 2 == 0) ? 1 : -1;
                iy += ((uiTick / 2) % 2 == 0) ? 0 : -1;
            }
            if (flashTicks > 0 && i == flashIndex) {
                iy -= 2;
            }
            gg.blit(HUD_TEX, ix, iy, iconU, 0, 16, 16, 256, 256);
        }
        String label = stacks + "/11";
        int col = (stacks >= 10 || execLocked) ? 0xFFFF7B89 : (stacks >= 8 ? 0xFFFFA86A : 0xFFEED08C);
        gg.drawString(font, label, startX + totalW + 6, y + 4, col, true);
    }

    private static void renderCornerSigils(GuiGraphics gg, int sw, int sh, boolean critical, float alpha) {
        int size = Math.min(128, Math.round(Math.min(sw, sh) * 0.24F));
        int srcU = critical ? 128 : 0;
        float sc = size / 128.0F;
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Mth.clamp(alpha, 0.0F, 1.0F));
        // 左上 / 右上 / 右下 / 左下 镜像四角（中央视野 75%+ 绝对通透）
        int[][] corners = {{0, 0, 0}, {sw, 0, 90}, {sw, sh, 180}, {0, sh, 270}};
        for (int[] c : corners) {
            PoseStack ps = gg.pose();
            ps.pushPose();
            ps.translate(c[0], c[1], 0);
            ps.mulPose(Axis.ZP.rotationDegrees(c[2]));
            ps.scale(sc, sc, 1.0F);
            gg.blit(HUD_TEX, 0, 0, srcU, 64, 128, 128, 256, 256);
            ps.popPose();
        }
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void renderWarn10Banner(GuiGraphics gg, Font font, int sw, int sh, float rem) {
        float fadeIn = Mth.clamp((68.0F - rem) / 8.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp(rem / 14.0F, 0.0F, 1.0F);
        float a = Math.min(fadeIn, fadeOut);
        int cy = Math.round(sh * 0.27F);
        String txt = I18n.exists("omniforge.goetyarcana.verdict.warn10")
                ? I18n.get("omniforge.goetyarcana.verdict.warn10")
                : "「汝之罪，已无可赦。」";
        int bw = Math.max(196, font.width(txt) + 46);
        int bx = (sw - bw) / 2;
        int bgA = (int) (188.0F * a);
        int rimA = (int) (235.0F * a);
        gg.fill(bx, cy - 12, bx + bw, cy + 12, (bgA << 24) | 0x160A18);
        gg.fill(bx, cy - 12, bx + bw, cy - 11, (rimA << 24) | 0xEEC66C);
        gg.fill(bx, cy + 11, bx + bw, cy + 12, (rimA << 24) | 0xEEC66C);
        gg.drawCenteredString(font, Component.literal(txt), sw / 2, cy - 4, ((int) (255.0F * a) << 24) | 0xFFE6A4);
    }

    private static void renderExecuteOverlay(GuiGraphics gg, Font font, int sw, int sh, float t) {
        float p = Mth.clamp(t / (float) EXEC_DURATION, 0.0F, 1.0F);
        float ease = p * p;
        float fade = t > EXEC_DURATION ? Mth.clamp(1.0F - (t - EXEC_DURATION) / 15.0F, 0.0F, 1.0F) : 1.0F;
        // 十一道暗金律法光楔从四周径向合拢（保留中央临终视角，不糊成纯黑）
        int cx = sw / 2, cy = sh / 2;
        float outerR = Math.max(sw, sh) * 0.62F;
        float r = Mth.lerp(ease, outerR, Math.min(sw, sh) * 0.16F);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 0.85F, 0.68F, 0.88F * fade);
        for (int i = 0; i < 11; i++) {
            float ang = i * (Mth.TWO_PI / 11.0F) + ease * 0.35F;
            PoseStack ps = gg.pose();
            ps.pushPose();
            ps.translate(cx + Mth.cos(ang) * r, cy + Mth.sin(ang) * r, 0);
            ps.mulPose(Axis.ZP.rotation(ang + Mth.PI));
            ps.scale(0.85F + 0.55F * ease, 0.38F + 0.32F * ease, 1.0F);
            gg.blit(HUD_TEX, -64, -32, 0, 192, 128, 64, 256, 256);
            ps.popPose();
        }
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 14~15t 白金审判锋芒瞬闪
        if (t >= 13.0F && t <= 16.5F) {
            float fl = 1.0F - Math.abs(t - 14.8F) / 1.8F;
            int fa = Mth.clamp((int) (fl * 135.0F), 0, 135);
            gg.fill(0, 0, sw, sh, (fa << 24) | 0xFFF2D4);
        }

        // 庄严处决判词
        String line = I18n.exists("omniforge.goetyarcana.verdict.execute11")
                ? I18n.get("omniforge.goetyarcana.verdict.execute11")
                : "「吾曾容许你窃取神权，却未曾赐予你永生。」";
        int lw = Math.max(256, font.width(line) + 54);
        int lx = (sw - lw) / 2;
        int ly = Math.round(sh * 0.25F);
        int bgA = (int) (210.0F * fade);
        int bdA = (int) (245.0F * fade);
        gg.fill(lx, ly - 13, lx + lw, ly + 13, (bgA << 24) | 0x1A060E);
        gg.fill(lx, ly - 13, lx + lw, ly - 12, (bdA << 24) | 0xFF5A6E);
        gg.fill(lx, ly + 12, lx + lw, ly + 13, (bdA << 24) | 0xEEC66C);
        gg.drawCenteredString(font, Component.literal(line), cx, ly - 4, ((int) (255.0F * fade) << 24) | 0xFFE8A6);
    }
}
