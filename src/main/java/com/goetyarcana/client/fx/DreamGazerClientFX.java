package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 徊梦凝视者（dream_gazer）客户端轻量梦核视觉错乱覆盖层（零 Mixin / 零 Shader）。
 * 由服务端网络包触发 {@link #onStarePulse(float)}，在屏幕四周柔和叠一层薰衣草紫暗角微颤与淡重影框，
 * 持续约 1.5 秒平滑衰减，重梦核氛围、不搞晕吐。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamGazerClientFX {

    private static float pulseAlpha = 0.0F;
    private static int pulseAge = 0;

    private DreamGazerClientFX() {
    }

    /** 服务端检测到玩家持续注视 dream_gazer > 1.2s 时发包调用。 */
    public static void onStarePulse(float intensity) {
        float clamped = Mth.clamp(intensity, 0.15F, 1.0F);
        pulseAlpha = Math.max(pulseAlpha, clamped);
        pulseAge = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (pulseAlpha > 0.005F) {
            pulseAge++;
            pulseAlpha *= 0.90F;
            if (pulseAlpha <= 0.01F) {
                pulseAlpha = 0.0F;
                pulseAge = 0;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiEvent.Post event) {
        if (pulseAlpha <= 0.01F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        // 柔和薰衣草梦核暗角微颤（绝不完全遮蔽视野）
        float tremor = Mth.sin(pulseAge * 1.15F) * 0.18F;
        int aEdge = Mth.clamp((int) ((pulseAlpha * 0.42F + Math.abs(tremor) * 0.12F) * 255.0F), 0, 140);
        int edgeCol = (aEdge << 24) | 0x4A3A78;
        int border = Math.max(10, Math.min(w, h) / 14);
        RenderSystem.enableBlend();
        g.fill(0, 0, w, border, edgeCol);
        g.fill(0, h - border, w, h, edgeCol);
        g.fill(0, border, border, h - border, edgeCol);
        g.fill(w - border, border, w, h - border, edgeCol);

        // 极淡横移重影细线，暗示“视线错位”
        int aLine = Mth.clamp((int) (pulseAlpha * 48.0F), 0, 64);
        int lineCol = (aLine << 24) | 0xD8B4FE;
        int shift = Math.round(Mth.sin(pulseAge * 0.85F) * 5.0F);
        g.fill(0, h / 3 + shift, w, h / 3 + shift + 1, lineCol);
        g.fill(0, (h * 2) / 3 - shift, w, (h * 2) / 3 - shift + 1, lineCol);
        RenderSystem.disableBlend();
    }
}
