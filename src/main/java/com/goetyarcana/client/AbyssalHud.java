package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 星渊坍缩（虚空套主动技）HUD 冷却图标：画在群魂汲取图标的左侧。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AbyssalHud implements IGuiOverlay {

    private static final ResourceLocation ICON =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/abyssal_collapse_hud.png");
    private static final ResourceLocation ICON_CD =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/abyssal_collapse_hud_cd.png");
    private static final int SIZE = 16;
    private static final int GAP = 22;

    private static int remaining;
    private static int total = 1;

    public static void setCooldown(int remainingTicks, int totalTicks) {
        remaining = Math.max(0, remainingTicks);
        total = Math.max(1, totalTicks);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "abyssal_collapse_cooldown",
                new AbyssalHud());
    }

    @Override
    public void render(net.minecraftforge.client.gui.overlay.ForgeGui gui, GuiGraphics graphics,
                       float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        if (!com.goetyarcana.event.VoidArmorEvents.isFullSet(mc.player)) {
            return;
        }

        boolean hasOffhand = !mc.player.getOffhandItem().isEmpty();
        int x = com.goetyarcana.client.ArmorSubSkillHud.computeAnchorX(screenWidth, hasOffhand, 0);
        int y = screenHeight - 22;
        ResourceLocation tex = remaining > 0 ? ICON_CD : ICON;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(SIZE / 18.0F, SIZE / 18.0F, 1.0F);
        graphics.blit(tex, 0, 0, 0, 0, 18, 18, 18, 18);
        graphics.pose().popPose();

        if (remaining > 0) {
            float ratio = Math.min(1.0F, remaining / (float) total);
            int maskHeight = Math.round(SIZE * ratio);
            graphics.fill(x, y, x + SIZE, y + maskHeight, 0xB0000000);
            int seconds = (int) Math.ceil(remaining / 20.0F);
            if (seconds > 0) {
                String text = String.valueOf(seconds);
                int w = mc.font.width(text);
                graphics.drawString(mc.font, text, x + (SIZE - w) / 2, y + 4, 0xFFE8CEFF, true);
            }
        }
    }

    private AbyssalHud() {
    }
}
