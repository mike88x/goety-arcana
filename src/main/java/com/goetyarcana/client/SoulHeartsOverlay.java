package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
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
 * <p>用 Forge 原生的 GUI overlay 顺序解决遮挡，不需要 Mixin：
 * 注册在 {@code PLAYER_HEALTH} 之上 → 排在生命值之后、护甲条之前。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SoulHeartsOverlay implements IGuiOverlay {

    private static final ResourceLocation FULL =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_heart.png");
    private static final ResourceLocation EMPTY =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/soul_heart_empty.png");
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
        // 只有穿齐灵魂套时才显示这排心
        if (!com.goetyarcana.combat.SoulArmor.isFullSet(minecraft.player)) {
            return;
        }
        int hearts = SoulHeartsCache.get(minecraft.player.getId());
        if (hearts <= 0) {
            return;
        }

        int rows = (hearts + MAX_PER_ROW - 1) / MAX_PER_ROW;
        // 行距与单行同高（10px），避免两行蓝心挤在一起
        int rowHeight = 10;
        int left = screenWidth / 2 - 91;
        // leftHeight 是"已占用高度"：当前这一格的顶部就是 height - leftHeight，
        // 心画在这格内（+1px 像原版红心那样略缩进），而不是再往上抬一格。
        int bandTop = screenHeight - gui.leftHeight;

        for (int i = 0; i < hearts; i++) {
            int row = i / MAX_PER_ROW;
            int col = i % MAX_PER_ROW;
            int x = left + col * 8;
            int y = bandTop + 1 - row * rowHeight;
            graphics.blit(FULL, x, y, 0, 0, ICON, ICON, ICON, ICON);
        }

        // 关键：把灵魂心占用的高度交给 leftHeight，护甲条自动无缝上移
        // 心本体 9px，只占 9px 高度（留 1px 视觉间隙，同时让护甲条贴近一点）
        gui.leftHeight += (rows - 1) * rowHeight + ICON;
    }
}
