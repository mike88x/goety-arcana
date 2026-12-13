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
 * 群魂汲取（Soul Siphon）技能冷却 HUD：
 * 在快捷栏右侧显示技能图标，冷却中叠加自下而上的遮罩与剩余秒数。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SoulSiphonHud implements IGuiOverlay {

    private static final ResourceLocation ICON =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_siphon_skill.png");
    private static final int SIZE = 16;

    /** 剩余冷却 tick 与总冷却，由 S2C 包更新。 */
    private static int remaining;
    private static int total = 1;

    public static void setCooldown(int remainingTicks, int totalTicks) {
        remaining = Math.max(0, remainingTicks);
        total = Math.max(1, totalTicks);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "soul_siphon_cooldown",
                new SoulSiphonHud());
    }

    @Override
    public void render(net.minecraftforge.client.gui.overlay.ForgeGui gui, GuiGraphics graphics,
                       float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        if (!com.goetyarcana.combat.SoulArmor.isFullSet(mc.player)) {
            return;
        }

        // 画在快捷栏左侧（左侧空间比右侧空，且不会被物品栏/生命条压住）
        boolean hasOffhand = !mc.player.getOffhandItem().isEmpty();
        int x = com.goetyarcana.client.ArmorSubSkillHud.computeAnchorX(screenWidth, hasOffhand, 0);
        int y = screenHeight - 22;
        // 贴图是 32×32，缩到 16×16 显示（直接 blit 只会取左上角四分之一）
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(SIZE / 32.0F, SIZE / 32.0F, 1.0F);
        graphics.blit(ICON, 0, 0, 0, 0, 32, 32, 32, 32);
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

    private SoulSiphonHud() {
    }
}
