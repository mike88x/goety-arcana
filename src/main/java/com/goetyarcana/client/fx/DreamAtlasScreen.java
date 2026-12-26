package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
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
 * 「活体梦渊星图」Shift+右键 全屏可交互 3D 星轨全息沙盘（V3.3 + 苍月双螺旋通天星塔 V4）
 * - 自动兼容寂梦魂渊 & Dev 试炼维度（goetyarcana:dev_sandbox）
 * - 左键拖拽 360° 自由旋转 / 右键或中键拖拽平移 / 滚轮缩放
 * - 模式切换：自动 / 周边真实地形 / 双螺旋星塔全息
 * - 分层透视：全览 / Ⅰ 基环 / Ⅱ 中旋 / Ⅲ 高旋 / Ⅳ 星冠
 */
public final class DreamAtlasScreen extends Screen {

    private static final ResourceLocation TEX_GLITCH =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_glitch.png");
    private static final String UI = "gui.goetyarcana.dream_atlas.";

    private final DreamAtlasHoloRenderer.CameraState cam = new DreamAtlasHoloRenderer.CameraState(-34.0F, 24.0F, 1.0F);
    private int mode = 0; // 0=自动, 1=地形, 2=星塔
    private int tierFilter = 0; // 0=全览, 1~4=分层
    private float openProgress = 0.0F;
    private int screenTicks = 0;

    private boolean draggingRotate = false;
    private boolean draggingPan = false;
    private double lastMouseX = 0, lastMouseY = 0;
    private double rightClickDownX = 0, rightClickDownY = 0;

    private List<DreamAtlasHoloRenderer.ProjectedMarker> lastMarkers = new ArrayList<>();
    @Nullable private DreamAtlasHoloRenderer.ProjectedMarker hoveredMarker = null;

    public DreamAtlasScreen() {
        super(Component.translatable("item.goetyarcana.dream_atlas"));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        super.init();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DREAM_ATLAS_OPEN.get(), 0.94F, 0.85F));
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
        return new int[]{padX, 40, Math.max(180, width - padX * 2), Math.max(140, height - 74)};
    }

    private boolean resolveSanctumMode(@Nullable LocalPlayer player, boolean activeDim) {
        if (mode == 1) return false;
        if (mode == 2) return true;
        if (!activeDim || player == null) return false;
        return DreamAtlasClientOverlay.insideTower(player);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean activeDim = player != null && DreamAtlasTerrainSampler.isAtlasActiveDimension(player.clientLevel);
        boolean glitch = player != null && player.hasEffect(ModEffects.DREAM_GLITCH.get());
        boolean showSanctum = resolveSanctumMode(player, activeDim);
        float time = DreamAtlasClientOverlay.getClientTicks() + partialTick;

        g.fill(0, 0, width, height, ((int) (208 * openProgress) << 24) | (glitch ? 0x16040A : 0x090714));
        int[] vp = viewport();
        int vx = vp[0], vy = vp[1], vw = vp[2], vh = vp[3];
        g.fill(vx, vy, vx + vw, vy + vh, ((int) (130 * openProgress) << 24) | (glitch ? 0x120308 : 0x0D0A1E));
        drawOutline(g, vx, vy, vw, vh, glitch ? 0xCCFF2A40 : 0xAA7CD8FF);

        BlockPos target = DreamAtlasClientOverlay.getTargetSanctum();
        double dist = (player != null && target != null) ? Math.hypot(player.getX() - target.getX() - 0.5, player.getZ() - target.getZ() - 0.5) : -1.0;
        double[] playerLocal = null;
        if (player != null && DreamAtlasTerrainSampler.hasAlignedSanctum() && DreamAtlasTerrainSampler.getAlignedOrigin() != null) {
            playerLocal = DreamAtlasTerrainSampler.worldToSanctumLocalD(
                    player.getX(), player.getY(), player.getZ(),
                    DreamAtlasTerrainSampler.getAlignedOrigin(), DreamAtlasTerrainSampler.getAlignedRotation());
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
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), target, activeDim);
            }
        }

        if (glitch) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 0.9F, 0.9F, (0.36F + 0.14F * Mth.sin(time * 0.5F)) * openProgress);
            g.blit(TEX_GLITCH, vx, vy, vw, vh, 0, 0, 256, 256, 256, 256);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        hoveredMarker = null;
        if (showSanctum && !lastMarkers.isEmpty()) {
            double bestD = 18.0;
            for (DreamAtlasHoloRenderer.ProjectedMarker m : lastMarkers) {
                if (m.sx() < vx + 8 || m.sx() > vx + vw - 8 || m.sy() < vy + 8 || m.sy() > vy + vh - 8) continue;
                double md = Math.hypot(mouseX - m.sx(), mouseY - m.sy());
                if (md < bestD) { bestD = md; hoveredMarker = m; }
            }
            for (DreamAtlasHoloRenderer.ProjectedMarker m : lastMarkers) {
                if (!m.kind().equals("module") || !m.active()) continue;
                if (m.sx() < vx + 14 || m.sx() > vx + vw - 14 || m.sy() < vy + 12 || m.sy() > vy + vh - 12) continue;
                String lbl = I18n.get(UI + "spiral." + m.id());
                int lw = font.width(lbl);
                int lx = Math.round(m.sx()) - lw / 2, ly = Math.round(m.sy()) - 10;
                boolean isHov = (hoveredMarker != null && hoveredMarker.kind().equals("module") && hoveredMarker.index() == m.index());
                g.fill(lx - 2, ly - 1, lx + lw + 2, ly + 9, isHov ? 0xD81B2C46 : 0xA8100C22);
                g.drawString(font, lbl, lx, ly, isHov ? 0xFFFFEC9E : (glitch ? 0xFFFF98A6 : 0xFFD8F0FF), false);
            }
        }

        renderTopBar(g, vx, vy, vw, mouseX, mouseY, showSanctum, glitch);
        renderBottomBar(g, vx, vy + vh + 6, vw, activeDim, dist, glitch);
        if (hoveredMarker != null) renderHoverTooltip(g, hoveredMarker, mouseX, mouseY, glitch);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderTopBar(GuiGraphics g, int vx, int vy, int vw, int mx, int my, boolean showSanctum, boolean glitch) {
        int barY = vy - 28, x = vx;
        String[] modeKeys = {"mode.auto", "mode.terrain", "mode.sanctum"};
        for (int i = 0; i < 3; i++) {
            String txt = I18n.get(UI + modeKeys[i]);
            int bw = Math.max(46, font.width(txt) + 12);
            drawPillButton(g, x, barY, bw, 20, txt, mode == i, mx >= x && mx <= x + bw && my >= barY && my <= barY + 20, glitch);
            x += bw + 4;
        }
        if (showSanctum) {
            x += 10;
            String[] tierKeys = {"tier.all", "spiral_tier.1", "spiral_tier.2", "spiral_tier.3", "spiral_tier.4"};
            for (int t = 0; t <= 4; t++) {
                String txt = I18n.get(UI + tierKeys[t]);
                int bw = Math.max(38, font.width(txt) + 10);
                drawPillButton(g, x, barY, bw, 20, txt, tierFilter == t, mx >= x && mx <= x + bw && my >= barY && my <= barY + 20, glitch);
                x += bw + 3;
            }
        }
        String rTxt = I18n.get(UI + "reset");
        int rw = Math.max(46, font.width(rTxt) + 12), rx = vx + vw - rw;
        drawPillButton(g, rx, barY, rw, 20, rTxt, false, mx >= rx && mx <= rx + rw && my >= barY && my <= barY + 20, glitch);
    }

    private void renderBottomBar(GuiGraphics g, int vx, int by, int vw, boolean activeDim, double dist, boolean glitch) {
        String status = !activeDim ? "§7" + I18n.get(UI + "asleep")
                : (dist < 0 ? I18n.get(UI + "locate")
                : (dist < 75.0 ? "§d" + I18n.get(UI + "near", Math.round(dist)) : I18n.get(UI + "distance", Math.round(dist))));
        LocalPlayer player = Minecraft.getInstance().player;
        BlockPos door = DreamAtlasClientOverlay.getTargetSanctum();
        if (activeDim && player != null && door != null && !resolveSanctumMode(player, true)) {
            status += DreamAtlasClientOverlay.bearing(player, door);
        }
        String seals = I18n.get(UI + "seals", DreamAtlasTerrainSampler.getLitCount(0),
                DreamAtlasTerrainSampler.getLitCount(1), DreamAtlasTerrainSampler.getLitCount(2));
        String hint = I18n.get(UI + "controls");
        g.drawString(font, status + "   §8|   §b" + seals, vx + 4, by + 4, glitch ? 0xFFFF7A8A : 0xFFD8EEFF, true);
        int hw = font.width(hint);
        if (hw < vw - font.width(status + seals) - 40) g.drawString(font, hint, vx + vw - hw - 4, by + 4, 0xFF9AB0CC, false);
    }

    private void renderHoverTooltip(GuiGraphics g, DreamAtlasHoloRenderer.ProjectedMarker m, int mx, int my, boolean glitch) {
        String title = m.kind().equals("node") ? I18n.get(UI + "node.title", m.tier()) : I18n.get(UI + "spiral." + m.id());
        String desc = m.kind().equals("node") ? I18n.get(UI + (m.active() ? "node.lit" : "node.unlit")) : I18n.get(UI + "spiral." + m.id() + ".desc");
        int w = Math.max(font.width(title), font.width(desc)) + 14, h = 28;
        int tx = Mth.clamp(mx + 12, 8, width - w - 8), ty = Mth.clamp(my - 10, 8, height - h - 8);
        g.fill(tx, ty, tx + w, ty + h, 0xE6100C22);
        drawOutline(g, tx, ty, w, h, glitch ? 0xEEFF3A4E : 0xCC90ECFF);
        g.drawString(font, title, tx + 7, ty + 5, 0xFFFFEEAA, false);
        g.drawString(font, desc, tx + 7, ty + 16, 0xFFCDE6FF, false);
    }

    private void drawPillButton(GuiGraphics g, int x, int y, int w, int h, String txt, boolean active, boolean hover, boolean glitch) {
        int bg = active ? (glitch ? 0xD05A1422 : 0xD01C4C6A) : (hover ? 0xB8242C4A : 0x90120E24);
        int border = active ? (glitch ? 0xFFFF4A60 : 0xFF9EF4FF) : (hover ? 0xCC8CC8F0 : 0x666C80AA);
        g.fill(x, y, x + w, y + h, bg);
        drawOutline(g, x, y, w, h, border);
        g.drawString(font, txt, x + (w - font.width(txt)) / 2, y + 6, active ? 0xFFFFFFFF : 0xFFD0E4F8, false);
    }

    private static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color); g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color); g.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int[] vp = viewport();
        int vx = vp[0], vy = vp[1], vw = vp[2], barY = vy - 28;
        if (button == 0 && mouseY >= barY && mouseY <= barY + 20) {
            int x = vx;
            for (int i = 0; i < 3; i++) {
                int bw = Math.max(46, font.width(I18n.get(UI + new String[]{"mode.auto", "mode.terrain", "mode.sanctum"}[i])) + 12);
                if (mouseX >= x && mouseX <= x + bw) { mode = i; return true; }
                x += bw + 4;
            }
            Minecraft mc = Minecraft.getInstance();
            boolean activeDim = mc.player != null && DreamAtlasTerrainSampler.isAtlasActiveDimension(mc.player.clientLevel);
            if (resolveSanctumMode(mc.player, activeDim)) {
                x += 10;
                String[] tk = {"tier.all", "spiral_tier.1", "spiral_tier.2", "spiral_tier.3", "spiral_tier.4"};
                for (int t = 0; t <= 4; t++) {
                    int bw = Math.max(38, font.width(I18n.get(UI + tk[t])) + 10);
                    if (mouseX >= x && mouseX <= x + bw) { tierFilter = t; return true; }
                    x += bw + 3;
                }
            }
            int rw = Math.max(46, font.width(I18n.get(UI + "reset")) + 12);
            if (mouseX >= vx + vw - rw && mouseX <= vx + vw) { resetCamera(); return true; }
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) { draggingRotate = true; lastMouseX = mouseX; lastMouseY = mouseY; return true; }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            draggingPan = true; lastMouseX = mouseX; lastMouseY = mouseY; rightClickDownX = mouseX; rightClickDownY = mouseY; return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingRotate) {
            cam.yawDeg += (float) ((mouseX - lastMouseX) * 0.65);
            cam.pitchDeg = Mth.clamp(cam.pitchDeg + (float) ((mouseY - lastMouseY) * 0.55), 8.0F, 82.0F);
            lastMouseX = mouseX; lastMouseY = mouseY; return true;
        }
        if (draggingPan) {
            cam.panX = Mth.clamp(cam.panX + (float) (mouseX - lastMouseX), -240.0F, 240.0F);
            cam.panY = Mth.clamp(cam.panY + (float) (mouseY - lastMouseY), -180.0F, 180.0F);
            lastMouseX = mouseX; lastMouseY = mouseY; return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) { draggingRotate = false; return true; }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            draggingPan = false;
            if (Math.hypot(mouseX - rightClickDownX, mouseY - rightClickDownY) < 4.5) onClose();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) { draggingPan = false; return true; }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override public boolean mouseScrolled(double mx, double my, double delta) {
        cam.zoom = Mth.clamp(cam.zoom + (float) (delta * 0.14), 0.55F, 2.4F); return true;
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_R) { resetCamera(); return true; }
        if (keyCode == GLFW.GLFW_KEY_TAB) { mode = (mode + 1) % 3; return true; }
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_5) { tierFilter = keyCode - GLFW.GLFW_KEY_1; return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void resetCamera() { cam.yawDeg = -34.0F; cam.pitchDeg = 24.0F; cam.zoom = 1.0F; cam.panX = 0.0F; cam.panY = 0.0F; }
}
