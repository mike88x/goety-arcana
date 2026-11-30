package com.goetyarcana.dev.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.goetyarcana.dev.DevBootstrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * 开发者面板：固定 256×192，直接按猫给的贴图 1:1 绘制。
 *
 * <p>按钮不自己发网络包：点一下就执行对应的 {@code /goetyarcana dev ...} 命令，
 * 由服务端统一处理（需要 OP 2）。</p>
 */
public class DevToolScreen extends Screen {

    private static final ResourceLocation PANEL = tex("dev_panel");
    private static final ResourceLocation BTN = tex("btn");
    private static final ResourceLocation TAB_TARGET = tex("tab_target");
    private static final ResourceLocation TAB_SELF = tex("tab_self");
    private static final ResourceLocation TAB_FX = tex("tab_fx");
    private static final ResourceLocation TAB_LOG = tex("tab_log");
    private static final ResourceLocation ACT_SOUL_FORM = tex("act_soul_form");
    private static final ResourceLocation ACT_EXECUTE = tex("act_execute");
    private static final ResourceLocation ACT_EROSION = tex("act_erosion");
    private static final ResourceLocation ACT_SHIELD = tex("act_shield");
    private static final ResourceLocation ACT_CHARGE = tex("act_charge");
    private static final ResourceLocation ACT_HOMING = tex("act_homing");
    private static final ResourceLocation ACT_FX = tex("act_fx");
    private static final ResourceLocation ACT_LOG_DUMP = tex("act_log_dump");

    private static final int WIDTH = 256;
    private static final int HEIGHT = 192;
    private static final int BTN_W = 110;
    private static final int BTN_H = 18;
    private static final int ICON = 16;

    private record Action(String label, String command, ResourceLocation icon) {
    }

    private final List<Action> actions = new ArrayList<>();
    private int leftPos;
    private int topPos;
    private int hovered = -1;

    public DevToolScreen() {
        super(Component.literal("Goety Arcana — Dev Tool"));
        actions.add(new Action("灵魂形态", "goetyarcana dev soul_form", ACT_SOUL_FORM));
        actions.add(new Action("处决（准星）", "goetyarcana dev execute", ACT_EXECUTE));
        actions.add(new Action("蓄力 0", "goetyarcana dev charge 0", ACT_CHARGE));
        actions.add(new Action("蓄力 1", "goetyarcana dev charge 1", ACT_CHARGE));
        actions.add(new Action("蓄力 2", "goetyarcana dev charge 2", ACT_CHARGE));
        actions.add(new Action("蓄力 3", "goetyarcana dev charge 3", ACT_CHARGE));
        actions.add(new Action("虚空之蚀 2 层", "goetyarcana dev erosion 2", ACT_EROSION));
        actions.add(new Action("护盾 10 颗", "goetyarcana dev shield 10", ACT_SHIELD));
        actions.add(new Action("追踪目标", "goetyarcana dev homing", ACT_HOMING));
        actions.add(new Action("特效 slash", "goetyarcana dev fx slash", ACT_FX));
        actions.add(new Action("导出日志", "goetyarcana log dump 100", ACT_LOG_DUMP));
        actions.add(new Action("清空自身效果", "effect clear @s", ACT_EROSION));
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(DevBootstrap.MOD_ID, "textures/gui/" + name + ".png");
    }

    @Override
    protected void init() {
        this.leftPos = (this.width - WIDTH) / 2;
        this.topPos = (this.height - HEIGHT) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        graphics.blit(PANEL, leftPos, topPos, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);

        // 页签（美化用；当前没有分页逻辑，全部动作一页显示）
        int tabY = topPos + 4;
        drawIcon(graphics, TAB_TARGET, leftPos + 8, tabY, 0x9FE8FF);
        drawIcon(graphics, TAB_SELF, leftPos + 28, tabY, 0x7E6899);
        drawIcon(graphics, TAB_FX, leftPos + 48, tabY, 0x7E6899);
        drawIcon(graphics, TAB_LOG, leftPos + 68, tabY, 0x7E6899);

        graphics.drawString(this.font, "Dev Tool", leftPos + 92, topPos + 7, 0xCAA8FC, false);

        // 两列按钮
        int colW = BTN_W + 8;
        int startX = leftPos + 10;
        int startY = topPos + 34;
        int rows = (actions.size() + 1) / 2;
        hovered = -1;
        for (int i = 0; i < actions.size(); i++) {
            int col = i / rows;
            int row = i % rows;
            int x = startX + col * colW;
            int y = startY + row * (BTN_H + 6);
            boolean hover = mouseX >= x && mouseX < x + BTN_W && mouseY >= y && mouseY < y + BTN_H;
            if (hover) {
                hovered = i;
            }
            drawButton(graphics, x, y, BTN_W, BTN_H, hover);
            Action action = actions.get(i);
            drawIcon(graphics, action.icon(), x + 3, y + 1, 0xE8CEFF);
            graphics.drawString(this.font, action.label(), x + 22, y + 5, hover ? 0xFFFFFF : 0xCBB8E8, false);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /**
     * 自写九宫格（不使用原版 blitNineSliced：它把贴图尺寸写死成 256×256，
     * 对 64×48 的 btn.png 会 UV 错位）。
     *
     * <p>单状态区域只有 16×16，边与中心必须只采样 1px 条带再拉伸，
     * 否则采样会跨到相邻状态（这就是之前"切了整行"的原因）。</p>
     */
    private void drawButton(GuiGraphics graphics, int x, int y, int w, int h, boolean hover) {
        int u = hover ? 16 : 0;
        int v = 0;
        int b = 3;
        int texW = 64;
        int texH = 48;
        int s = 16;
        // 四角 3×3
        graphics.blit(BTN, x, y, u, v, b, b, texW, texH);
        graphics.blit(BTN, x + w - b, y, u + s - b, v, b, b, texW, texH);
        graphics.blit(BTN, x, y + h - b, u, v + s - b, b, b, texW, texH);
        graphics.blit(BTN, x + w - b, y + h - b, u + s - b, v + s - b, b, b, texW, texH);
        // 四边：只取 1px 条带后拉伸
        graphics.blit(BTN, x + b, y, u + b, v, w - 2 * b, b, 1, texW, texH);
        graphics.blit(BTN, x + b, y + h - b, u + b, v + s - 1, w - 2 * b, b, 1, texW, texH);
        graphics.blit(BTN, x, y + b, u, v + b, b, h - 2 * b, 1, texW, texH);
        graphics.blit(BTN, x + w - b, y + b, u + s - 1, v + b, b, h - 2 * b, 1, texW, texH);
        // 中心：1px 拉伸
        graphics.blit(BTN, x + b, y + b, u + b, v + b, w - 2 * b, h - 2 * b, 1, texW, texH);
    }

    private void drawIcon(GuiGraphics graphics, ResourceLocation icon, int x, int y, int color) {
        float r = ((color >> 16) & 0xFF) / 255.0F;
        float g = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        RenderSystem.setShaderColor(r, g, b, 1.0F);
        graphics.blit(icon, x, y, 0, 0, ICON, ICON, ICON, ICON);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            Action action = actions.get(hovered);
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.connection != null) {
                // 直接以玩家身份执行命令；没有权限时服务端会回"权限不足"
                mc.player.connection.sendCommand(action.command());
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
