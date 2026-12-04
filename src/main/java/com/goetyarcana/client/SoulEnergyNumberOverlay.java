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
        int souls = SoulArmor.soulEnergy(mc.player);
        if (souls <= 0) {
            return;
        }
        int centerX = screenWidth / 2 + com.Polarice3.Goety.config.MainConfig.SoulGuiHorizontal.get();
        int barY = screenHeight + com.Polarice3.Goety.config.MainConfig.SoulGuiVertical.get();

        String text = String.valueOf(souls);
        int width = mc.font.width(text);
        int x = centerX - width / 2;
        // Goety 的条本体画在 y = barY - 7、高 5px（见其 drawHUD 字节码），
        // 字体 8px 高，因此上移 2px 让它垂直居中压在条内。
        int y = barY - 9;
        graphics.drawString(mc.font, text, x, y, 0xFFFFFFFF, false);
    }

    private SoulEnergyNumberOverlay() {
    }
}
