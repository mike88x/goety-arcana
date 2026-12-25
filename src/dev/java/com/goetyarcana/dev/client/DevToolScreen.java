package com.goetyarcana.dev.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.goetyarcana.dev.DevBootstrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 开发者面板：固定 256×192，顶部 4 个真分页，每页 2 列 × 6 行。
 *
 * <p>按钮不发网络包：点一下直接以玩家身份执行 {@code /goetyarcana dev ...} 命令。</p>
 */
public class DevToolScreen extends Screen {

    private static final ResourceLocation PANEL = tex("dev_panel");
    private static final ResourceLocation BTN = tex("btn");
    private static final ResourceLocation TAB_NIGHT = tex("tab_target");
    private static final ResourceLocation TAB_SPAWN = tex("tab_self");
    private static final ResourceLocation TAB_KIT = tex("tab_fx");
    private static final ResourceLocation TAB_DIAG = tex("tab_log");
    private static final ResourceLocation ACT_SOUL_FORM = tex("act_soul_form");
    private static final ResourceLocation ACT_EXECUTE = tex("act_execute");
    private static final ResourceLocation ACT_EROSION = tex("act_erosion");
    private static final ResourceLocation ACT_SHIELD = tex("act_shield");
    private static final ResourceLocation ACT_CHARGE = tex("act_charge");
    private static final ResourceLocation ACT_HOMING = tex("act_homing");
    private static final ResourceLocation ACT_FX = tex("act_fx");
    private static final ResourceLocation ACT_LOG = tex("act_log_dump");

    private static final int WIDTH = 256;
    private static final int HEIGHT = 192;
    private static final int BTN_W = 112;
    private static final int BTN_H = 18;
    private static final int ICON = 16;
    private static final int TAB_ICON = 16;

    private record Action(String label, String command, ResourceLocation icon) {
    }

    private final List<List<Action>> pages = new ArrayList<>();
    private int page = 0;
    private int leftPos;
    private int topPos;
    private int hovered = -1;
    private int devCharge = 0;

    public DevToolScreen() {
        super(Component.literal("Goety Arcana — Dev Tool"));
        pages.add(List.of(
                a("一键搭祭坛", "goetyarcana dev build_altar", ACT_FX),
            a("切换 Dev 维度", "goetyarcana dev tp_dev_dim", ACT_FX),
                a("尖啸之夜 开", "goetyarcana dev shriek_night on", ACT_FX),
                a("尖啸之夜 关", "goetyarcana dev shriek_night off", ACT_FX),
                a("难度 Ⅰ 阶", "goetyarcana dev shriek_tier 1", ACT_EROSION),
                a("难度 Ⅱ 阶", "goetyarcana dev shriek_tier 2", ACT_EROSION),
                a("难度 Ⅲ 阶", "goetyarcana dev shriek_tier 3", ACT_EROSION),
                a("难度 自动", "goetyarcana dev shriek_tier auto", ACT_EROSION),
                a("裂隙 主世界", "goetyarcana dev shriek_rift 0", ACT_FX),
                a("裂隙 下界", "goetyarcana dev shriek_rift 1", ACT_FX),
                a("裂隙 末地", "goetyarcana dev shriek_rift 2", ACT_FX),
                a("一键清场", "goetyarcana dev shriek_clear", ACT_EXECUTE),
                a("状态诊断", "goetyarcana dev status", ACT_LOG)));
        pages.add(List.of(
                a("刷 幽鸣怨灵", "goetyarcana dev shriek_spawn wraith", ACT_SOUL_FORM),
                a("刷 提灯招魂俑", "goetyarcana dev shriek_spawn lantern", ACT_SOUL_FORM),
                a("刷 裂隙潜猎者", "goetyarcana dev shriek_spawn stalker", ACT_SOUL_FORM),
                a("挂 灵魂盾", "goetyarcana dev shriek_shield", ACT_SHIELD),
                a("拼骸 开场", "goetyarcana dev amalgam_intro", ACT_EXECUTE),
                a("动作 11 横劈", "goetyarcana dev amalgam_act 11", ACT_CHARGE),
                a("动作 12 砸地", "goetyarcana dev amalgam_act 12", ACT_CHARGE),
                a("动作 13 爆核", "goetyarcana dev amalgam_act 13", ACT_CHARGE),
                a("动作 14 撕咬", "goetyarcana dev amalgam_act 14", ACT_CHARGE),
                a("挂 魂啸狂暴", "goetyarcana dev shriek_effect frenzy", ACT_EROSION),
                a("挂 魂啸侵蚀", "goetyarcana dev shriek_effect erosion", ACT_EROSION),
                a("处决 准星目标", "goetyarcana dev execute", ACT_EXECUTE)));
        pages.add(List.of(
                a("配装 虚空套", "goetyarcana dev kit void", ACT_SHIELD),
                a("配装 灵魂套", "goetyarcana dev kit soul", ACT_SHIELD),
                a("配装 骸啸裂颚", "goetyarcana dev kit shriekmaw", ACT_CHARGE),
                a("武器 满充能", "goetyarcana dev shriekmaw_charge", ACT_CHARGE),
                a("回满血", "goetyarcana dev heal", ACT_SHIELD),
                a("切 创造", "gamemode creative", ACT_SOUL_FORM),
                a("切 生存", "gamemode survival", ACT_SOUL_FORM),
                a("灵魂形态", "goetyarcana dev soul_form", ACT_SOUL_FORM),
                a("护盾 10 颗", "goetyarcana dev shield 10", ACT_SHIELD),
                a("蓄力 循环", "goetyarcana dev charge_cycle", ACT_CHARGE),
                a("清空自身效果", "effect clear @s", ACT_EROSION),
                a("追踪目标", "goetyarcana dev homing", ACT_HOMING)));
        pages.add(List.of(
                a("复活 夫妻守卫", "goetyarcana dev sanctum_pair", ACT_SOUL_FORM),
                a("时间 正午", "goetyarcana dev shriek_time noon", ACT_HOMING),
                a("时间 黄昏", "goetyarcana dev shriek_time dusk", ACT_HOMING),
                a("时间 午夜", "goetyarcana dev shriek_time midnight", ACT_HOMING),
                a("导出日志 100", "goetyarcana log dump 100", ACT_LOG),
                a("特效 slash", "goetyarcana dev fx slash", ACT_FX),
                a("特效 rift", "goetyarcana dev fx rift", ACT_FX),
                a("特效 execution", "goetyarcana dev fx execution", ACT_FX),
                a("复活 雕像夫妻", "goetyarcana dev sanctum_pair statue", ACT_SOUL_FORM),
                a("测试 触发女狂暴", "goetyarcana dev sanctum_pair enrage_cantor", ACT_FX),
                a("测试 触发男狂暴", "goetyarcana dev sanctum_pair enrage_bulwark", ACT_FX),
                a("日志 DEBUG 开关", "goetyarcana log level debug", ACT_LOG)));
    }

    private static Action a(String label, String command, ResourceLocation icon) {
        return new Action(label, command, icon);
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

        ResourceLocation[] tabs = {TAB_NIGHT, TAB_SPAWN, TAB_KIT, TAB_DIAG};
        for (int i = 0; i < tabs.length; i++) {
            int x = leftPos + 8 + i * 20;
            int y = topPos + 4;
            boolean selected = i == page;
            drawIcon(graphics, tabs[i], x, y, selected ? 0xFFFFFF : 0x6E5A88);
            if (selected) {
                graphics.fill(x, y + TAB_ICON + 1, x + TAB_ICON, y + TAB_ICON + 3, 0xC778FF);
            }
        }
        graphics.drawString(this.font, "Dev Tool  |  尖啸之夜 P" + (page + 1),
                leftPos + 92, topPos + 7, 0xCAA8FC, false);

        List<Action> actions = pages.get(page);
        int colW = BTN_W + 8;
        int startX = leftPos + 8;
        int startY = topPos + 32;
        int rows = 6;
        hovered = -1;
        for (int i = 0; i < actions.size(); i++) {
            int col = i / rows;
            int row = i % rows;
            int x = startX + col * colW;
            int y = startY + row * (BTN_H + 4);
            boolean hover = mouseX >= x && mouseX < x + BTN_W && mouseY >= y && mouseY < y + BTN_H;
            if (hover) {
                hovered = i;
            }
            drawButton(graphics, x, y, BTN_W, BTN_H, hover);
            Action action = actions.get(i);
            drawIcon(graphics, action.icon(), x + 3, y + 1, 0xE8CEFF);
            graphics.drawString(this.font, action.label(), x + 22, y + 5,
                    hover ? 0xFFFFFF : 0xCBB8E8, false);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawButton(GuiGraphics graphics, int x, int y, int w, int h, boolean hover) {
        int u = hover ? 16 : 0;
        int b = 3;
        int s = 16;
        int texW = 64;
        int texH = 48;
        graphics.blit(BTN, x, y, u, 0, b, b, texW, texH);
        graphics.blit(BTN, x + w - b, y, u + s - b, 0, b, b, texW, texH);
        graphics.blit(BTN, x, y + h - b, u, s - b, b, b, texW, texH);
        graphics.blit(BTN, x + w - b, y + h - b, u + s - b, s - b, b, b, texW, texH);
        graphics.blit(BTN, x + b, y, u + b, 0, w - 2 * b, b, 1, texW, texH);
        graphics.blit(BTN, x + b, y + h - b, u + b, s - 1, w - 2 * b, b, 1, texW, texH);
        graphics.blit(BTN, x, y + b, u, b, b, h - 2 * b, 1, texW, texH);
        graphics.blit(BTN, x + w - b, y + b, u + s - 1, b, b, h - 2 * b, 1, texW, texH);
        graphics.blit(BTN, x + b, y + b, u + b, b, w - 2 * b, h - 2 * b, 1, texW, texH);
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
        if (button == 0) {
            int tabY = topPos + 4;
            if (mouseY >= tabY && mouseY < tabY + TAB_ICON) {
                for (int i = 0; i < 4; i++) {
                    int x = leftPos + 8 + i * 20;
                    if (mouseX >= x && mouseX < x + TAB_ICON) {
                        this.page = i;
                        return true;
                    }
                }
            }
            if (hovered >= 0 && hovered < pages.get(page).size()) {
                Action action = pages.get(page).get(hovered);
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.connection != null) {
                    mc.player.connection.sendCommand(action.command());
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
