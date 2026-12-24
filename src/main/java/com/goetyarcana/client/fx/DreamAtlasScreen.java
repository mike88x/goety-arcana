package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 「活体梦渊星图」Shift+右键 全屏可交互 3D 星轨全息沙盘（Phase 3A V3.1）
 * - 左键拖拽 360° 自由旋转 / 右键或中键拖拽平移 / 滚轮缩放
 * - 模式切换：自动 / 周边真实地形 / 神殿 10 模块全息
 * - 圣殿分层透视：全览 / Ⅰ 锚海 / Ⅱ 浮殿 / Ⅲ 天廊 / Ⅳ 星门
 * - 悬停 3D 模块或印柱显示中文浮卡与实时封印进度
 */
public final class DreamAtlasScreen extends Screen {

    private static final ResourceLocation TEX_GLITCH =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_glitch.png");
    private static final String UI = "gui.goetyarcana.dream_atlas.";

    private final DreamAtlasHoloRenderer.CameraState cam = new DreamAtlasHoloRenderer.CameraState(-32.0F, 34.0F, 1.0F);
    private int mode = 0; // 0=自动, 1=地形, 2=神殿
    private int tierFilter = 0; // 0=全览, 1~4=分层
    private float openProgress = 0.0F;
    private int screenTicks = 0;

    private boolean draggingRotate = false;
    private boolean draggingPan = false;
    private double lastMouseX = 0;
    private double lastMouseY = 0;
    private double rightClickDownX = 0;
    private double rightClickDownY = 0;

    private List<DreamAtlasHoloRenderer.ProjectedMarker> lastMarkers = new ArrayList<>();
    @Nullable
    private DreamAtlasHoloRenderer.ProjectedMarker hoveredMarker = null;

    public DreamAtlasScreen() {
        super(Component.translatable("item.goetyarcana.dream_atlas"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_OPEN.get(), 0.94F, 0.85F));
        openProgress = 0.05F;
    }

    @Override
    public void tick() {
        super.tick();
        screenTicks++;
        openProgress = Mth.lerp(0.22F, openProgress, 1.0F);
    }

    private int[] viewport() {
        int padX = Math.max(20, width / 20);
        int top = 40;
        int bottom = height - 34;
        return new int[]{padX, top, Math.max(180, width - padX * 2), Math.max(140, bottom - top)};
    }

    private boolean resolveSanctumMode(@Nullable LocalPlayer player, boolean inAbyss) {
        if (mode == 1) return false;
        if (mode == 2) return true;
        if (!inAbyss || player == null) return false;
        if (DreamAtlasTerrainSampler.hasAlignedSanctum()) return true;
        BlockPos target = DreamAtlasClientOverlay.getTargetSanctum();
        if (target == null) return false;
        double dist = Math.hypot(player.getX() - target.getX(), player.getZ() - target.getZ());
        return dist <= 160.0;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean inAbyss = player != null && player.level().dimension() == ModDimensions.DREAM_ABYSS;
        boolean glitch = player != null && player.hasEffect(ModEffects.DREAM_GLITCH.get());
        boolean showSanctum = resolveSanctumMode(player, inAbyss);
        float time = DreamAtlasClientOverlay.getClientTicks() + partialTick;

        // 1) 深渊星盘暗玻璃遮罩背景
        int bgAlpha = (int) (208 * openProgress);
        g.fill(0, 0, width, height, (bgAlpha << 24) | (glitch ? 0x16040A : 0x090714));

        int[] vp = viewport();
        int vx = vp[0], vy = vp[1], vw = vp[2], vh = vp[3];
        int frameCol = glitch ? 0xCCFF2A40 : 0xAA7CD8FF;
        g.fill(vx, vy, vx + vw, vy + vh, (int) (130 * openProgress) << 24 | (glitch ? 0x120308 : 0x0D0A1E));
        drawOutline(g, vx, vy, vw, vh, frameCol);

        // 2) 3D 全息主视口
        BlockPos target = DreamAtlasClientOverlay.getTargetSanctum();
        double dist = -1.0;
        double[] playerLocal = null;
        if (player != null && target != null) {
            dist = Math.hypot(player.getX() - target.getX(), player.getZ() - target.getZ());
        }
        if (player != null && DreamAtlasTerrainSampler.hasAlignedSanctum() && DreamAtlasTerrainSampler.getAlignedOrigin() != null) {
            playerLocal = DreamAtlasTerrainSampler.worldToSanctumLocalD(
                    player.getX(), player.getY(), player.getZ(),
                    DreamAtlasTerrainSampler.getAlignedOrigin(),
                    DreamAtlasTerrainSampler.getAlignedRotation()
            );
        }

        int hoveredModIdx = (hoveredMarker != null && hoveredMarker.kind().equals("module")) ? hoveredMarker.index() : -1;
        if (showSanctum) {
            lastMarkers = DreamAtlasHoloRenderer.renderSanctumMode(
                    g, vx, vy, vw, vh, cam, time, openProgress, tierFilter, hoveredModIdx, glitch, playerLocal);
        } else {
            lastMarkers = List.of();
            if (player != null) {
                DreamAtlasHoloRenderer.renderTerrainMode(
                        g, vx, vy, vw, vh, cam, time, openProgress, glitch,
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), target, inAbyss);
            }
        }

        // 3) 凝视者失真边缘叠加 + 血字低语
        if (glitch) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 0.9F, 0.9F, (0.36F + 0.14F * Mth.sin(time * 0.5F)) * openProgress);
            g.blit(TEX_GLITCH, vx, vy, vw, vh, 0, 0, 256, 256, 256, 256);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            String whisper = I18n.get(UI + "whisper." + ((screenTicks / 48) % 4));
            int ww = font.width(whisper);
            int wx = vx + vw / 2 - ww / 2 + Math.round(Mth.sin(time * 1.8F) * 4.0F);
            int wy = vy + vh / 2 - 4 + Math.round(Mth.cos(time * 1.3F) * 3.0F);
            g.drawString(font, whisper, wx, wy, 0xFFFF3848, true);
        }

        // 4) 3D 悬浮标签 + 鼠标悬停拾取
        hoveredMarker = null;
        if (showSanctum && !lastMarkers.isEmpty()) {
            double bestD = 18.0;
            for (DreamAtlasHoloRenderer.ProjectedMarker m : lastMarkers) {
                if (m.sx() < vx + 8 || m.sx() > vx + vw - 8 || m.sy() < vy + 8 || m.sy() > vy + vh - 8) continue;
                double md = Math.hypot(mouseX - m.sx(), mouseY - m.sy());
                if (md < bestD) {
                    bestD = md;
                    hoveredMarker = m;
                }
            }
            for (DreamAtlasHoloRenderer.ProjectedMarker m : lastMarkers) {
                if (!m.kind().equals("module") || !m.active()) continue;
                if (m.sx() < vx + 14 || m.sx() > vx + vw - 14 || m.sy() < vy + 12 || m.sy() > vy + vh - 12) continue;
                String lbl = I18n.get(UI + "module." + m.id());
                int lw = font.width(lbl);
                int lx = Math.round(m.sx()) - lw / 2;
                int ly = Math.round(m.sy()) - 12;
                boolean isHov = (hoveredMarker != null && hoveredMarker.kind().equals("module") && hoveredMarker.index() == m.index());
                g.fill(lx - 2, ly - 1, lx + lw + 2, ly + 9, isHov ? 0xD81B2C46 : 0xA8100C22);
                g.drawString(font, lbl, lx, ly, isHov ? 0xFFFFEC9E : (glitch ? 0xFFFF98A6 : 0xFFD8F0FF), false);
            }
        }

        // 5) 顶部控制栏（模式 + 分层切片 + 复位）
        renderTopBar(g, vx, vy, vw, mouseX, mouseY, showSanctum, glitch);

        // 6) 底部状态条（距离 + 三重封印进度 + 操作提示）
        renderBottomBar(g, vx, vy + vh + 6, vw, inAbyss, dist, glitch);

        // 7) 悬停详情浮卡
        if (hoveredMarker != null) {
            renderHoverTooltip(g, hoveredMarker, mouseX, mouseY, glitch);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderTopBar(GuiGraphics g, int vx, int vy, int vw, int mouseX, int mouseY, boolean showSanctum, boolean glitch) {
        int barY = vy - 28;
        int x = vx;
        String[] modeKeys = {"mode.auto", "mode.terrain", "mode.sanctum"};
        for (int i = 0; i < 3; i++) {
            String txt = I18n.get(UI + modeKeys[i]);
            int bw = Math.max(46, font.width(txt) + 12);
            boolean active = (mode == i);
            boolean hov = mouseX >= x && mouseX <= x + bw && mouseY >= barY && mouseY <= barY + 20;
            drawPillButton(g, x, barY, bw, 20, txt, active, hov, glitch);
            x += bw + 4;
        }

        if (showSanctum) {
            x += 10;
            String[] tierKeys = {"tier.all", "tier.1", "tier.2", "tier.3", "tier.4"};
            for (int t = 0; t <= 4; t++) {
                String txt = I18n.get(UI + tierKeys[t]);
                int bw = Math.max(38, font.width(txt) + 10);
                boolean active = (tierFilter == t);
                boolean hov = mouseX >= x && mouseX <= x + bw && mouseY >= barY && mouseY <= barY + 20;
                drawPillButton(g, x, barY, bw, 20, txt, active, hov, glitch);
                x += bw + 3;
            }
        }

        // 右侧复位视角按钮
        String resetTxt = I18n.get(UI + "reset");
        int rw = Math.max(46, font.width(resetTxt) + 12);
        int rx = vx + vw - rw;
        boolean rHov = mouseX >= rx && mouseX <= rx + rw && mouseY >= barY && mouseY <= barY + 20;
        drawPillButton(g, rx, barY, rw, 20, resetTxt, false, rHov, glitch);
    }

    private void renderBottomBar(GuiGraphics g, int vx, int by, int vw, boolean inAbyss, double dist, boolean glitch) {
        String status;
        if (!inAbyss) {
            status = "§7" + I18n.get(UI + "asleep");
        } else if (dist < 0) {
            status = I18n.get(UI + "locate");
        } else if (dist < 75.0) {
            status = "§d" + I18n.get(UI + "near", Math.round(dist));
        } else {
            status = I18n.get(UI + "distance", Math.round(dist));
        }
        String seals = I18n.get(UI + "seals",
                DreamAtlasTerrainSampler.getLitCount(0),
                DreamAtlasTerrainSampler.getLitCount(1),
                DreamAtlasTerrainSampler.getLitCount(2));
        String hint = I18n.get(UI + "controls");

        g.drawString(font, status + "   §8|   §b" + seals, vx + 4, by + 4, glitch ? 0xFFFF7A8A : 0xFFD8EEFF, true);
        int hw = font.width(hint);
        if (hw < vw - font.width(status + seals) - 40) {
            g.drawString(font, hint, vx + vw - hw - 4, by + 4, 0xFF9AB0CC, false);
        }
    }

    private void renderHoverTooltip(GuiGraphics g, DreamAtlasHoloRenderer.ProjectedMarker m, int mx, int my, boolean glitch) {
        String title;
        String desc;
        if (m.kind().equals("node")) {
            title = I18n.get(UI + "node.title", m.tier());
            desc = I18n.get(UI + (m.active() ? "node.lit" : "node.unlit"));
        } else {
            title = I18n.get(UI + "module." + m.id());
            desc = I18n.get(UI + "module." + m.id() + ".desc");
        }
        int w = Math.max(font.width(title), font.width(desc)) + 14;
        int h = 28;
        int tx = Mth.clamp(mx + 12, 8, width - w - 8);
        int ty = Mth.clamp(my - 10, 8, height - h - 8);
        g.fill(tx, ty, tx + w, ty + h, 0xE6100C22);
        drawOutline(g, tx, ty, w, h, glitch ? 0xEEFF3A4E : 0xCC90ECFF);
        g.drawString(font, title, tx + 7, ty + 5, 0xFFFFEEAA, false);
        g.drawString(font, desc, tx + 7, ty + 16, 0xFFCDE6FF, false);
    }

    private void drawPillButton(GuiGraphics g, int x, int y, int w, int h, String txt,
                                boolean active, boolean hover, boolean glitch) {
        int bg = active
                ? (glitch ? 0xD05A1422 : 0xD01C4C6A)
                : (hover ? 0xB8242C4A : 0x90120E24);
        int border = active
                ? (glitch ? 0xFFFF4A60 : 0xFF9EF4FF)
                : (hover ? 0xCC8CC8F0 : 0x666C80AA);
        g.fill(x, y, x + w, y + h, bg);
        drawOutline(g, x, y, w, h, border);
        int tw = font.width(txt);
        g.drawString(font, txt, x + (w - tw) / 2, y + 6, active ? 0xFFFFFFFF : 0xFFD0E4F8, false);
    }

    private static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int[] vp = viewport();
        int vx = vp[0], vy = vp[1], vw = vp[2];
        int barY = vy - 28;

        // 顶部栏按钮命中检测
        if (button == 0 && mouseY >= barY && mouseY <= barY + 20) {
            int x = vx;
            String[] modeKeys = {"mode.auto", "mode.terrain", "mode.sanctum"};
            for (int i = 0; i < 3; i++) {
                int bw = Math.max(46, font.width(I18n.get(UI + modeKeys[i])) + 12);
                if (mouseX >= x && mouseX <= x + bw) {
                    mode = i;
                    return true;
                }
                x += bw + 4;
            }
            Minecraft mc = Minecraft.getInstance();
            boolean inAbyss = mc.player != null && mc.player.level().dimension() == ModDimensions.DREAM_ABYSS;
            if (resolveSanctumMode(mc.player, inAbyss)) {
                x += 10;
                String[] tierKeys = {"tier.all", "tier.1", "tier.2", "tier.3", "tier.4"};
                for (int t = 0; t <= 4; t++) {
                    int bw = Math.max(38, font.width(I18n.get(UI + tierKeys[t])) + 10);
                    if (mouseX >= x && mouseX <= x + bw) {
                        tierFilter = t;
                        return true;
                    }
                    x += bw + 3;
                }
            }
            int rw = Math.max(46, font.width(I18n.get(UI + "reset")) + 12);
            if (mouseX >= vx + vw - rw && mouseX <= vx + vw) {
                resetCamera();
                return true;
            }
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingRotate = true;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            draggingPan = true;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            rightClickDownX = mouseX;
            rightClickDownY = mouseY;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingRotate) {
            cam.yawDeg += (float) ((mouseX - lastMouseX) * 0.65);
            cam.pitchDeg = Mth.clamp(cam.pitchDeg + (float) ((mouseY - lastMouseY) * 0.55), 10.0F, 82.0F);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        if (draggingPan) {
            cam.panX = Mth.clamp(cam.panX + (float) (mouseX - lastMouseX), -240.0F, 240.0F);
            cam.panY = Mth.clamp(cam.panY + (float) (mouseY - lastMouseY), -180.0F, 180.0F);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingRotate = false;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            draggingPan = false;
            // 轻点右键（未拖拽）直接收起
            if (Math.hypot(mouseX - rightClickDownX, mouseY - rightClickDownY) < 4.5) {
                onClose();
            }
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            draggingPan = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        cam.zoom = Mth.clamp(cam.zoom + (float) (delta * 0.14), 0.55F, 2.4F);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_R) {
            resetCamera();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            mode = (mode + 1) % 3;
            return true;
        }
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_5) {
            tierFilter = keyCode - GLFW.GLFW_KEY_1;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void resetCamera() {
        cam.yawDeg = -32.0F;
        cam.pitchDeg = 34.0F;
        cam.zoom = 1.0F;
        cam.panX = 0.0F;
        cam.panY = 0.0F;
    }
}
