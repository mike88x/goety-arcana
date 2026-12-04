package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 灵魂能量数字显示：跟随 Goety 的灵魂能量条位置（读取它的 GUI 偏移配置），
 * 在能量条上方居中显示当前灵魂总量，方便核对吸取/消耗数值。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SoulEnergyNumberOverlay implements IGuiOverlay {

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("soul_energy_number", new SoulEnergyNumberOverlay());
    }

    @Override
    public void render(net.minecraftforge.client.gui.overlay.ForgeGui gui, GuiGraphics graphics,
                       float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        int souls = com.goetyarcana.client.SoulEnergyCache.get();
        if (souls <= 0) {
            return;
        }
        int centerX = screenWidth / 2 + com.Polarice3.Goety.config.MainConfig.SoulGuiHorizontal.get();
        int barY = screenHeight + com.Polarice3.Goety.config.MainConfig.SoulGuiVertical.get();
        // Goety 灵魂条内槽中心（实测 [centerX+7..+128] x [barY-19..-10]）
        float barCenterX = centerX + 67.5F;
        float barCenterY = barY - 4.0F;
        String text = String.valueOf(souls);
        float scale = 0.65F;
        int textW = mc.font.width(text);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(barCenterX, barCenterY, 0.0F);
        pose.scale(scale, scale, 1.0F);
        graphics.drawString(mc.font, text, -textW / 2.0F, -3.5F, 0xFFFFFFFF, true);
        pose.popPose();
    }

    private SoulEnergyNumberOverlay() {
    }
}
