package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 徊梦凝视者（dream_gazer）客户端原生四重视觉崩坏覆盖层（零 Mixin / 零 Shader / 零第三方库）。
 *
 * <ol>
 *   <li>CRT 黑白/冷青像素雪花噪点（低强度侵蚀四周边缘保留中央视野，高强度/爆裂扩散全屏）；</li>
 *   <li>水平信号撕裂与青/品红双通道色差错位条带 + 极淡扫描暗线；</li>
 *   <li>梦核幻觉：边缘闪现的裂瞳残影 + 混淆乱码交替的低语残字；</li>
 *   <li>原生镜头微畸变：轻量失重歪斜（Roll）、轻微震颤与 FOV 抽紧回弹。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DreamGazerClientFX {

    private static float targetIntensity = 0.0F;
    private static float glitchIntensity = 0.0F;
    private static int holdTicks = 0;
    private static int burstTicks = 0;
    private static int tickCounter = 0;
    private static int whisperIndex = 0;

    private DreamGazerClientFX() {
    }

    /** 向后兼容旧调用：等价于 {@code onStareGlitch(intensity, false)}。 */
    public static void onStarePulse(float intensity) {
        onStareGlitch(intensity, false);
    }

    /**
     * 服务端按阶段驱动视觉崩坏效果。
     *
     * @param intensity 目标强度（0.15..1.0）
     * @param burst     是否为贴脸惊吓瞬间（触发全屏雪花爆裂与中央裂瞳残影）
     */
    public static void onStareGlitch(float intensity, boolean burst) {
        float clamped = Mth.clamp(intensity, 0.15F, 1.0F);
        targetIntensity = Math.max(targetIntensity, clamped);
        glitchIntensity = Math.max(glitchIntensity, clamped * 0.85F);
        holdTicks = burst ? 18 : 10;
        if (burst) {
            burstTicks = 18;
            whisperIndex = Math.floorMod(tickCounter + 1, 4);
        } else if (holdTicks == 10 && tickCounter % 24 == 0) {
            whisperIndex = Math.floorMod(whisperIndex + 1, 4);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickCounter++;
        if (burstTicks > 0) {
            burstTicks--;
        }
        if (holdTicks > 0) {
            holdTicks--;
            glitchIntensity = Mth.lerp(0.35F, glitchIntensity, targetIntensity);
        } else {
            targetIntensity *= 0.82F;
            glitchIntensity *= 0.84F;
            if (glitchIntensity < 0.015F) {
                glitchIntensity = 0.0F;
                targetIntensity = 0.0F;
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (glitchIntensity <= 0.02F && burstTicks <= 0) {
            return;
        }
        float power = Math.max(glitchIntensity, burstTicks / 18.0F);
        float t = tickCounter + (float) event.getPartialTick();
        float roll = Mth.sin(t * 0.65F) * 2.8F * power;
        float jitter = burstTicks > 0 ? 1.65F * (burstTicks / 18.0F) : 0.75F * power;
        float yawJitter = Mth.sin(t * 7.3F) * jitter;
        float pitchJitter = Mth.cos(t * 8.1F) * jitter * 0.75F;
        // 严格限幅避免晕动症
        event.setRoll(event.getRoll() + Mth.clamp(roll, -4.5F, 4.5F));
        event.setYaw(event.getYaw() + Mth.clamp(yawJitter, -2.5F, 2.5F));
        event.setPitch(event.getPitch() + Mth.clamp(pitchJitter, -2.0F, 2.0F));
    }

    @SubscribeEvent
    public static void onComputeFov(ComputeFovModifierEvent event) {
        if (glitchIntensity <= 0.02F && burstTicks <= 0) {
            return;
        }
        float mod = 1.0F - glitchIntensity * 0.06F - Mth.sin(tickCounter * 0.55F) * 0.02F * glitchIntensity;
        if (burstTicks > 0) {
            float b = burstTicks / 18.0F;
            mod -= 0.09F * b * b;
        }
        event.setNewFovModifier(event.getNewFovModifier() * Mth.clamp(mod, 0.80F, 1.05F));
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiEvent.Post event) {
        if (glitchIntensity <= 0.02F && burstTicks <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        float power = Mth.clamp(Math.max(glitchIntensity, burstTicks / 18.0F), 0.0F, 1.0F);
        int seed = (tickCounter / 2) * 0x9E3779B9 + 0x7F4A7C15;

        RenderSystem.enableBlend();
        try {
            // 1. 极淡冷暗 CRT 扫描线（无紫屏遮罩）
            int scanAlpha = Mth.clamp((int) (power * 52.0F), 0, 62);
            int scanColor = (scanAlpha << 24) | 0x070B10;
            for (int y = 0; y < h; y += 3) {
                g.fill(0, y, w, y + 1, scanColor);
            }

            // 2. CRT 黑白/冷青像素雪花噪点（低强度集中在边缘，高强度/爆裂扩散全屏）
            int snowCount = Math.min(460, 70 + Math.round(power * 340.0F));
            boolean fullScreenSnow = power >= 0.72F || burstTicks > 0;
            for (int i = 0; i < snowCount; i++) {
                int s1 = hash(seed ^ (i * 0x85EBCA6B));
                int s2 = hash(s1 ^ 0xC2B2AE35);
                int nx = Math.floorMod(s1, Math.max(1, w));
                int ny = Math.floorMod(s2, Math.max(1, h));

                float dx = (nx / (float) Math.max(1, w)) * 2.0F - 1.0F;
                float dy = (ny / (float) Math.max(1, h)) * 2.0F - 1.0F;
                float edgeDist = Math.max(Math.abs(dx), Math.abs(dy));
                if (!fullScreenSnow && edgeDist < 0.62F - power * 0.25F) {
                    continue;
                }

                int pw = (s1 & 3) == 0 ? 4 : 2;
                int ph = (s2 & 7) == 0 ? 3 : 2;
                int tone = (s1 >>> 8) & 3;
                int rgb = switch (tone) {
                    case 0 -> 0xE6F4F7; // 冷白雪花
                    case 1 -> 0x8EA0AA; // 灰噪
                    case 2 -> 0x10161D; // 深黑断帧
                    default -> 0x7CE7FA; // 极轻冷青点
                };
                int na = Mth.clamp((int) ((75 + (s2 & 63)) * (0.45F + power * 0.55F)), 0, 175);
                g.fill(nx, ny, Math.min(w, nx + pw), Math.min(h, ny + ph), (na << 24) | rgb);
            }

            // 3. 水平信号撕裂与青/品红双通道色差错位条带
            int tearCount = burstTicks > 0 ? 12 : Math.max(3, Math.round(power * 9.0F));
            for (int i = 0; i < tearCount; i++) {
                int s = hash(seed ^ ((i + 31) * 0x27D4EB2F));
                int ty = Math.floorMod(s, Math.max(1, h - 6));
                int th = 1 + ((s >>> 12) & 3);
                int tw = w / 5 + Math.floorMod(s >>> 16, Math.max(1, (w * 3) / 5));
                int tx = Math.floorMod(s >>> 8, Math.max(1, w)) - tw / 4;
                int x0 = Math.max(0, tx);
                int x1 = Math.min(w, tx + tw);
                int split = 1 + ((s >>> 4) & 1);
                int ta = Mth.clamp((int) (power * 96.0F), 0, 118);

                g.fill(x0, Math.max(0, ty - split), x1, Math.min(h, ty + th - split), (ta << 24) | 0x58F0FF);
                g.fill(x0, Math.max(0, ty + split), x1, Math.min(h, ty + th + split), (ta << 24) | 0xE85CFF);
                if ((i & 1) == 0) {
                    int coreRgb = (s & 1) == 0 ? 0x090C11 : 0xF0F7FA;
                    int ca = Mth.clamp((int) (power * 135.0F), 0, 165);
                    g.fill(x0, ty, x1, Math.min(h, ty + Math.max(1, th - 1)), (ca << 24) | coreRgb);
                }
            }

            // 4. 梦核幻觉：裂瞳残影（余光闪现 + 贴脸爆裂中央重影）
            if (power >= 0.45F || burstTicks > 0) {
                if (burstTicks > 0) {
                    float ba = Mth.clamp(burstTicks / 18.0F, 0.0F, 1.0F);
                    drawPhantomEye(g, w / 2, h / 2 - 4, 2.2F, ba * 0.88F);
                    drawPhantomEye(g, w / 5, h / 3, 1.0F, ba * 0.45F);
                    drawPhantomEye(g, (w * 4) / 5, (h * 2) / 3, 1.0F, ba * 0.45F);
                } else {
                    int phase = tickCounter % 18;
                    if (phase < 6) {
                        float ea = (1.0F - phase / 6.0F) * Mth.clamp((power - 0.35F) * 1.15F, 0.0F, 0.72F);
                        boolean leftSide = ((tickCounter / 18) & 1) == 0;
                        int ex = leftSide ? Math.max(46, w / 6) : Math.min(w - 46, (w * 5) / 6);
                        int ey = h / 3 + (((tickCounter / 18) % 3) - 1) * (h / 8);
                        drawPhantomEye(g, ex, ey, 1.15F, ea);
                    }
                }
            }

            // 5. 低语乱码残字（屏幕边缘闪烁，不挡准星）
            if (power >= 0.45F || burstTicks > 0) {
                Font font = mc.font;
                int idx = Math.floorMod(whisperIndex, 4);
                boolean scrambled = (tickCounter % 7) == 0 || (tickCounter % 13) == 0;
                Component raw = Component.translatable("fx.goetyarcana.dream_gazer.whisper." + idx);
                Component text = scrambled ? raw.copy().withStyle(s -> s.withObfuscated(true)) : raw;
                int textW = font.width(text);
                int tx = (w - textW) / 2;
                int ty = burstTicks > 0 ? (h * 3) / 4 : Math.max(24, h / 6);
                int ta = Mth.clamp((int) (power * 210.0F), 0, 235);
                int jitterX = (tickCounter % 3) - 1;
                g.drawString(font, text, tx + jitterX + 1, ty, ((ta / 2) << 24) | 0x58F0FF, false);
                g.drawString(font, text, tx - jitterX - 1, ty, ((ta / 2) << 24) | 0xE85CFF, false);
                g.drawString(font, text, tx, ty, (ta << 24) | 0xECF4F8, false);
            }
        } finally {
            RenderSystem.disableBlend();
        }
    }

    /** 使用纯 GuiGraphics.fill 绘制像素几何裂瞳残影（黑曜菱框 + 苍白虹膜 + 裂开竖瞳）。 */
    private static void drawPhantomEye(GuiGraphics g, int cx, int cy, float scale, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        int outerR = Math.max(8, Math.round(20 * scale));
        int outerH = Math.max(4, Math.round(9 * scale));
        int aDark = Mth.clamp((int) (alpha * 220.0F), 0, 235);
        int aCyan = Mth.clamp((int) (alpha * 140.0F), 0, 175);
        int aIris = Mth.clamp((int) (alpha * 205.0F), 0, 225);

        // 轻微冷青/品红残影框
        fillDiamond(g, cx - 2, cy, outerR + 1, outerH + 1, (aCyan << 24) | 0x58F0FF);
        fillDiamond(g, cx + 2, cy, outerR + 1, outerH + 1, (aCyan << 24) | 0xE85CFF);
        // 黑曜外框
        fillDiamond(g, cx, cy, outerR, outerH, (aDark << 24) | 0x0C0A14);
        // 苍白虹膜
        int irisR = Math.max(5, Math.round(13 * scale));
        int irisH = Math.max(3, Math.round(6 * scale));
        fillDiamond(g, cx, cy, irisR, irisH, (aIris << 24) | 0xE6EDF5);
        // 裂开竖瞳与错位裂痕
        int pw = Math.max(2, Math.round(2.5F * scale));
        int ph = Math.max(3, Math.round(6.5F * scale));
        g.fill(cx - pw / 2, cy - ph, cx + (pw + 1) / 2, cy - 1, (aDark << 24) | 0x09070F);
        g.fill(cx - pw / 2 + 1, cy + 1, cx + (pw + 1) / 2 + 1, cy + ph, (aDark << 24) | 0x09070F);
        g.fill(cx - irisR - 2, cy, cx + irisR + 2, cy + 1, (aDark << 24) | 0x09070F);
    }

    private static void fillDiamond(GuiGraphics g, int cx, int cy, int halfW, int halfH, int argb) {
        int step = Math.max(1, halfH / 7);
        for (int dy = -halfH; dy <= halfH; dy += step) {
            float ratio = 1.0F - (Math.abs(dy) / (float) Math.max(1, halfH));
            int span = Math.round(halfW * ratio * ratio);
            if (span <= 0) {
                continue;
            }
            g.fill(cx - span, cy + dy, cx + span, cy + dy + step, argb);
        }
    }

    private static int hash(int x) {
        x ^= (x >>> 16);
        x *= 0x7FEB352D;
        x ^= (x >>> 15);
        x *= 0x846CA68B;
        x ^= (x >>> 16);
        return x;
    }
}
