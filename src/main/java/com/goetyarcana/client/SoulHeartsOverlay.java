package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.VoidSoulReworkVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 灵魂护盾心：画在红心（含吸收金心）正上方，并把占用高度加进
 * {@link ForgeGui#leftHeight}，让护甲条自动顶到灵魂心上面。
 *
 * <p>配合动态灵心体系（5~10 颗、低魂自动切换为单颗至高 6 伤的凝实高盾心），
 * 根据 {@link VoidSoulReworkVisuals#isHardenedHearts(int)} 自动切换普通/凝实贴图。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SoulHeartsOverlay implements IGuiOverlay {

    private static final ResourceLocation FULL =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_heart.png");
    private static final ResourceLocation HARDENED =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_heart_hardened.png");
    private static final int ICON = 9;
    private static final int MAX_PER_ROW = 10;

    private SoulHeartsOverlay() {
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "soul_shield_hearts",
                new SoulHeartsOverlay());
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                       int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.options.hideGui
                || minecraft.player.isCreative() || minecraft.player.isSpectator()) {
            return;
        }
        if (!gui.shouldDrawSurvivalElements()) {
            return;
        }
        if (!com.goetyarcana.combat.SoulArmor.isFullSet(minecraft.player)) {
            return;
        }
        int hearts = SoulHeartsCache.get(minecraft.player.getId());
        if (hearts <= 0) {
            return;
        }

        boolean hardened = VoidSoulReworkVisuals.isHardenedHearts(minecraft.player.getId());
        ResourceLocation tex = hardened ? HARDENED : FULL;

        int rows = (hearts + MAX_PER_ROW - 1) / MAX_PER_ROW;
        int rowHeight = 10;
        int left = screenWidth / 2 - 91;
        int bandTop = screenHeight - gui.leftHeight;

        for (int i = 0; i < hearts; i++) {
            int row = i / MAX_PER_ROW;
            int col = i % MAX_PER_ROW;
            int x = left + col * 8;
            int y = bandTop + 1 - row * rowHeight;
            graphics.blit(tex, x, y, 0, 0, ICON, ICON, ICON, ICON);
        }

        gui.leftHeight += (rows - 1) * rowHeight + ICON;
    }
}
