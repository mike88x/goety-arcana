package com.goetyarcana.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 「活体梦渊星图」纯原生 3D 星轨全息渲染引擎（Phase 3A V3.1）
 * - 使用 MC 1.20.1 原生 GuiGraphics.bufferSource().getBuffer(RenderType.gui()) + Matrix4f
 * - 零 Mixin / 零自定义 Shader / 零自发光渲染层 / 零关混色 / 零加法透明
 * - 内置 3D 透视投影 + Painter's Algorithm 深度排序 + 双层发光星轨细带
 * - 支持：① 周边真实 3D 地形/浮岛扫描全息  ② V3 神殿 10 模块完整立体全息  ③ 凝视者 3D 猩红线框巨眼污染
 */
public final class DreamAtlasHoloRenderer {

    public static final class CameraState {
        public float yawDeg;
        public float pitchDeg;
        public float zoom;
        public float panX;
        public float panY;

        public CameraState(float yawDeg, float pitchDeg, float zoom) {
            this.yawDeg = yawDeg;
            this.pitchDeg = pitchDeg;
            this.zoom = zoom;
        }
    }

    /** V3 神殿 10 模块精确定义（局部坐标相对 nave 原点 (0,0,0)）。 */
    public record ModuleDef(
            String id,
            int tier,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float floorY,
            int colorRgb,
            boolean floating,
            boolean glassDome,
            boolean octagonal
    ) {}

    public static final ModuleDef[] MODULES = {
            new ModuleDef("nave",        2,  0,  3,   0, 24, 28, 24,  9, 0x8CE8FF, true,  false, false),
            new ModuleDef("gate",        1,  0, -5,  25, 24, 27, 60, -1, 0x66D2FF, false, false, false),
            new ModuleDef("rituals",     2, -25, 3,   0, -1, 27, 24, 10, 0xC896FF, true,  false, false),
            new ModuleDef("library",     2, -23, 4,  25, -3, 25, 43,  9, 0xF0C87A, true,  false, false),
            new ModuleDef("alchemy",     2,  25, 3,   0, 49, 27, 24,  9, 0x6BF0B4, true,  false, false),
            new ModuleDef("armory",      2,  27, 4,  25, 47, 25, 43,  9, 0xFFA66B, true,  false, false),
            new ModuleDef("gallery",     3,   6, 8, -25, 18, 31, -1, 16, 0xB8DCFF, true,  false, false),
            new ModuleDef("observatory", 3, -13, 10,-23,  5, 30, -5, 15, 0x7CEBFF, true,  true,  false),
            new ModuleDef("reliquary",   3,  19, 10,-23, 37, 29, -5, 15, 0xD69BFF, true,  false, false),
            new ModuleDef("apex",        4,  -1, 11,-52, 25, 32,-26, 19, 0xFFE38E, true,  false, true)
    };

    /** 8 大派系颜色（用于顶层 apex 碑柱装饰）。 */
    private static final int[] FACTION_COLORS = {
            0x8CE0FF, 0xB87EFF, 0xFF7B42, 0x74D86C,
            0x62D8C8, 0xC892FF, 0x4EA6B8, 0x9EEBFF
    };

    public record ProjectedMarker(
            String kind, // "module" or "node"
            int index,
            int tier,
            String id,
            float sx,
            float sy,
            float depth,
            boolean active
    ) {}

    private static final class DrawQuad {
        final float x0, y0, x1, y1, x2, y2, x3, y3;
        final int r, g, b, a;
        final float depth;

        DrawQuad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                 int r, int g, int b, int a, float depth) {
            this.x0 = x0; this.y0 = y0;
            this.x1 = x1; this.y1 = y1;
            this.x2 = x2; this.y2 = y2;
            this.x3 = x3; this.y3 = y3;
            this.r = r; this.g = g; this.b = b; this.a = a;
            this.depth = depth;
        }
    }

    private static final class DrawLine {
        final float x0, y0, x1, y1;
        final float width;
        final int r, g, b, a;
        final float depth;

        DrawLine(float x0, float y0, float x1, float y1, float width,
                 int r, int g, int b, int a, float depth) {
            this.x0 = x0; this.y0 = y0;
            this.x1 = x1; this.y1 = y1;
            this.width = width;
            this.r = r; this.g = g; this.b = b; this.a = a;
            this.depth = depth;
        }
    }

    private static final class ProjCtx {
        final float cx, cy;
        final float scale;
        final float fov;
        final float sinY, cosY, sinP, cosP;
        final float time;
        final boolean glitch;
        final float glitchStrength;
        final List<DrawQuad> quads = new ArrayList<>(1024);
        final List<DrawLine> lines = new ArrayList<>(1024);
        final List<ProjectedMarker> markers = new ArrayList<>(24);

        ProjCtx(float cx, float cy, float scale, CameraState cam, float time, boolean glitch, float glitchStrength) {
            this.cx = cx + cam.panX;
            this.cy = cy + cam.panY;
            this.scale = scale * cam.zoom;
            this.fov = 260.0F;
            float yr = cam.yawDeg * Mth.DEG_TO_RAD;
            float pr = cam.pitchDeg * Mth.DEG_TO_RAD;
            this.sinY = Mth.sin(yr);
            this.cosY = Mth.cos(yr);
            this.sinP = Mth.sin(pr);
            this.cosP = Mth.cos(pr);
            this.time = time;
            this.glitch = glitch;
            this.glitchStrength = glitchStrength;
        }

        /** 返回 [sx, sy, depth]，depth 越大越远离相机。 */
        float[] project(float x, float y, float z) {
            if (glitch) {
                float tear = Mth.sin(time * 2.4F + y * 0.55F + z * 0.19F);
                if (tear > 0.72F) {
                    x += tear * 3.6F * glitchStrength;
                }
                y += Mth.cos(time * 1.9F + x * 0.23F) * 0.85F * glitchStrength;
            }
            // 绕 Y 轴偏航
            float rx = x * cosY - z * sinY;
            float rz = x * sinY + z * cosY;
            // 绕 X 轴俯仰
            float ry = y * cosP - rz * sinP;
            float depth = y * sinP + rz * cosP;
            float persp = fov / Math.max(40.0F, fov + depth * 0.9F);
            return new float[]{
                    cx + rx * scale * persp,
                    cy - ry * scale * persp,
                    depth
            };
        }

        void addQuad(float[] p0, float[] p1, float[] p2, float[] p3, int rgb, int alpha) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25F;
            quads.add(new DrawQuad(p0[0], p0[1], p1[0], p1[1], p2[0], p2[1], p3[0], p3[1],
                    (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha, d));
        }

        void addGlowLine(float[] p0, float[] p1, int rgb, int alpha, float coreWidth) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2]) * 0.5F;
            int r = (rgb >> 16) & 255;
            int g = (rgb >> 8) & 255;
            int b = rgb & 255;
            // 双层星轨发光：外晕 + 亮芯
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], coreWidth * 2.4F, r, g, b, Math.max(8, alpha / 4), d + 0.05F));
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], coreWidth, Math.min(255, r + 35), Math.min(255, g + 35), Math.min(255, b + 35), alpha, d));
        }

        void addLine(float[] p0, float[] p1, int rgb, int alpha, float width) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2]) * 0.5F;
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], width,
                    (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha, d));
        }

        void addDiamond(float sx, float sy, float depth, float radius, int rgb, int alpha) {
            if (alpha <= 1) return;
            int r = (rgb >> 16) & 255;
            int g = (rgb >> 8) & 255;
            int b = rgb & 255;
            quads.add(new DrawQuad(
                    sx, sy - radius,
                    sx + radius, sy,
                    sx, sy + radius,
                    sx - radius, sy,
                    r, g, b, alpha, depth));
        }

        void flush(GuiGraphics g) {
            quads.sort(Comparator.comparingDouble((DrawQuad q) -> -q.depth));
            lines.sort(Comparator.comparingDouble((DrawLine l) -> -l.depth));

            Matrix4f mat = g.pose().last().pose();
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());

            for (DrawQuad q : quads) {
                vc.vertex(mat, q.x0, q.y0, 0).color(q.r, q.g, q.b, q.a).endVertex();
                vc.vertex(mat, q.x1, q.y1, 0).color(q.r, q.g, q.b, q.a).endVertex();
                vc.vertex(mat, q.x2, q.y2, 0).color(q.r, q.g, q.b, q.a).endVertex();
                vc.vertex(mat, q.x3, q.y3, 0).color(q.r, q.g, q.b, q.a).endVertex();
            }

            for (DrawLine l : lines) {
                float dx = l.x1 - l.x0;
                float dy = l.y1 - l.y0;
                float len = (float) Math.hypot(dx, dy);
                if (len < 0.01F) continue;
                float nx = (-dy / len) * (l.width * 0.5F);
                float ny = (dx / len) * (l.width * 0.5F);
                vc.vertex(mat, l.x0 + nx, l.y0 + ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x1 + nx, l.y1 + ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x1 - nx, l.y1 - ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x0 - nx, l.y0 - ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
            }
            g.flush();
        }
    }

    private DreamAtlasHoloRenderer() {}

    /** 渲染黄道星盘底座（缓慢双向自转的双环刻度）。 */
    private static void drawAstrolabeBase(ProjCtx ctx, float radius, float baseY, int colPrimary, int colSecondary, float alphaScale) {
        int segs = 36;
        float rot1 = ctx.time * 0.008F;
        float rot2 = -ctx.time * 0.012F;
        float rOuter = radius;
        float rInner = radius * 0.72F;

        for (int i = 0; i < segs; i++) {
            float a0 = rot1 + (float) (i * Math.PI * 2.0 / segs);
            float a1 = rot1 + (float) ((i + 1) * Math.PI * 2.0 / segs);
            float[] p0 = ctx.project(Mth.cos(a0) * rOuter, baseY, Mth.sin(a0) * rOuter);
            float[] p1 = ctx.project(Mth.cos(a1) * rOuter, baseY, Mth.sin(a1) * rOuter);
            ctx.addLine(p0, p1, colPrimary, (int) (96 * alphaScale), i % 3 == 0 ? 1.5F : 0.9F);
            if (i % 3 == 0) {
                float[] t0 = ctx.project(Mth.cos(a0) * (rOuter - 3.0F), baseY, Mth.sin(a0) * (rOuter - 3.0F));
                ctx.addLine(t0, p0, colSecondary, (int) (130 * alphaScale), 1.0F);
            }

            float b0 = rot2 + (float) (i * Math.PI * 2.0 / segs);
            float b1 = rot2 + (float) ((i + 1) * Math.PI * 2.0 / segs);
            if (i % 2 == 0) {
                float[] q0 = ctx.project(Mth.cos(b0) * rInner, baseY - 0.8F, Mth.sin(b0) * rInner);
                float[] q1 = ctx.project(Mth.cos(b1) * rInner, baseY - 0.8F, Mth.sin(b1) * rInner);
                ctx.addLine(q0, q1, colSecondary, (int) (72 * alphaScale), 0.9F);
            }
        }
        // 四向主轴
        for (int k = 0; k < 4; k++) {
            float a = (float) (k * Math.PI * 0.5);
            float[] p0 = ctx.project(Mth.cos(a) * rOuter, baseY, Mth.sin(a) * rOuter);
            float[] p1 = ctx.project(-Mth.cos(a) * rOuter, baseY, -Mth.sin(a) * rOuter);
            if (k < 2) ctx.addLine(p0, p1, colPrimary, (int) (46 * alphaScale), 0.8F);
        }
    }

    /** 渲染 3D 线框盒体 + 轻微透明顶/侧面全息膜。 */
    private static void drawHoloBox(ProjCtx ctx, float x0, float y0, float z0, float x1, float y1, float z1,
                                    int rgb, int faceAlpha, int edgeAlpha, float edgeWidth, boolean fillAllSides) {
        float[][] c = {
                ctx.project(x0, y0, z0), ctx.project(x1, y0, z0),
                ctx.project(x1, y0, z1), ctx.project(x0, y0, z1),
                ctx.project(x0, y1, z0), ctx.project(x1, y1, z0),
                ctx.project(x1, y1, z1), ctx.project(x0, y1, z1)
        };
        if (faceAlpha > 0) {
            ctx.addQuad(c[4], c[5], c[6], c[7], rgb, faceAlpha + 12); // 顶面
            ctx.addQuad(c[0], c[1], c[2], c[3], rgb, Math.max(6, faceAlpha - 10)); // 底面
            if (fillAllSides) {
                ctx.addQuad(c[0], c[1], c[5], c[4], rgb, faceAlpha);
                ctx.addQuad(c[1], c[2], c[6], c[5], rgb, Math.max(6, faceAlpha - 4));
                ctx.addQuad(c[2], c[3], c[7], c[6], rgb, faceAlpha);
                ctx.addQuad(c[3], c[0], c[4], c[7], rgb, Math.max(6, faceAlpha - 6));
            }
        }
        int[][] edges = {
                {0,1},{1,2},{2,3},{3,0},
                {4,5},{5,6},{6,7},{7,4},
                {0,4},{1,5},{2,6},{3,7}
        };
        for (int[] e : edges) {
            if (edgeWidth >= 1.25F) {
                ctx.addGlowLine(c[e[0]], c[e[1]], rgb, edgeAlpha, edgeWidth);
            } else {
                ctx.addLine(c[e[0]], c[e[1]], rgb, edgeAlpha, edgeWidth);
            }
        }
    }

    /** 渲染倒锥晶簇底托（象征浮空殿堂底部轻盈悬垂）。 */
    private static void drawFloatingSpire(ProjCtx ctx, float cx, float topY, float cz, float halfW, float depth, int rgb, int alpha) {
        float[] tip = ctx.project(cx, topY - depth, cz);
        float[][] base = {
                ctx.project(cx - halfW, topY, cz - halfW),
                ctx.project(cx + halfW, topY, cz - halfW),
                ctx.project(cx + halfW, topY, cz + halfW),
                ctx.project(cx - halfW, topY, cz + halfW)
        };
        for (int i = 0; i < 4; i++) {
            float[] a = base[i];
            float[] b = base[(i + 1) & 3];
            ctx.addLine(a, tip, rgb, alpha, 0.9F);
            ctx.addQuad(a, b, tip, tip, rgb, Math.max(4, alpha / 4));
        }
    }

    /** 渲染「凝视者 dream_glitch」中央猩红 3D 线框巨眼。 */
    private static void drawGlitchEye(ProjCtx ctx, float x, float y, float z, float size, float alphaScale) {
        float open = 0.42F + 0.34F * Mth.sin(ctx.time * 0.14F);
        int segs = 20;
        float[] prevUp = null;
        float[] prevDn = null;
        float rot = ctx.time * 0.04F;
        for (int i = 0; i <= segs; i++) {
            float t = (i / (float) segs) * 2.0F - 1.0F;
            float ex = t * size;
            float ey = (1.0F - t * t) * size * open;
            float ez = Mth.sin(t * 2.2F + rot) * size * 0.18F;
            float[] up = ctx.project(x + ex, y + ey, z + ez);
            float[] dn = ctx.project(x + ex, y - ey, z - ez);
            if (prevUp != null) {
                ctx.addGlowLine(prevUp, up, 0xFF283C, (int) (225 * alphaScale), 1.5F);
                ctx.addGlowLine(prevDn, dn, 0xFF1A30, (int) (225 * alphaScale), 1.5F);
            }
            if (i % 4 == 0 && i > 0 && i < segs) {
                ctx.addLine(up, dn, 0xCC1624, (int) (90 * alphaScale), 0.8F);
            }
            prevUp = up;
            prevDn = dn;
        }
        // 竖瞳与旋转虹膜环
        float[] pt = ctx.project(x, y + size * open * 0.72F, z);
        float[] pb = ctx.project(x, y - size * open * 0.72F, z);
        ctx.addGlowLine(pt, pb, 0xFFFFD8DE, (int) (235 * alphaScale), 1.8F);
        float ir = size * 0.36F;
        float[] pPrev = null;
        for (int i = 0; i <= 16; i++) {
            float a = rot * 2.2F + (float) (i * Math.PI * 2.0 / 16.0);
            float[] p = ctx.project(x + Mth.cos(a) * ir, y + Mth.sin(a) * ir, z + Mth.sin(a * 2.0F) * 1.4F);
            if (pPrev != null) ctx.addGlowLine(pPrev, p, 0xFF3E50, (int) (190 * alphaScale), 1.1F);
            pPrev = p;
        }
    }

    /**
     * ① 渲染周边真实 3D 地形/浮岛扫描全息模式。
     */
    public static void renderTerrainMode(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            CameraState cam,
            float time,
            float openProgress,
            boolean glitch,
            double playerX, double playerY, double playerZ,
            float playerYawDeg,
            @Nullable net.minecraft.core.BlockPos targetPos,
            boolean inAbyss
    ) {
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float baseScale = Math.min(vw, vh) / 96.0F;
        ProjCtx ctx = new ProjCtx(vx + vw * 0.5F, vy + vh * 0.53F, baseScale, cam, time, glitch, 0.85F);

        int colPrimary = glitch ? 0xFF283C : 0x7CE8FF;
        int colSecondary = glitch ? 0xCC182B : 0xB88CFF;
        drawAstrolabeBase(ctx, 42.0F, -10.0F, colPrimary, colSecondary, openProgress * 0.9F);

        // 从采样网格按 2x2 降采样渲染流畅全息线框地形（25x25 节点 -> 仅 625 个顶点）
        int n = DreamAtlasTerrainSampler.GRID_SIZE;
        int stride = 2;
        int seaBase = 62;
        boolean hasGrid = DreamAtlasTerrainSampler.hasValidGrid();

        if (hasGrid && inAbyss) {
            float offX = (float) (DreamAtlasTerrainSampler.getCenterBlockX() - playerX);
            float offZ = (float) (DreamAtlasTerrainSampler.getCenterBlockZ() - playerZ);

            for (int gz = 0; gz < n - stride; gz += stride) {
                for (int gx = 0; gx < n - stride; gx += stride) {
                    int idx = gz * n + gx;
                    byte k = DreamAtlasTerrainSampler.cellKind[idx];
                    if (k == DreamAtlasTerrainSampler.KIND_EMPTY) continue;

                    float wx = (gx - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offX;
                    float wz = (gz - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offZ;
                    float wx2 = wx + stride * DreamAtlasTerrainSampler.STEP;
                    float wz2 = wz + stride * DreamAtlasTerrainSampler.STEP;

                    float h00 = (DreamAtlasTerrainSampler.topHeight[idx] - seaBase) * 0.55F;
                    float h10 = (DreamAtlasTerrainSampler.topHeight[gz * n + (gx + stride)] - seaBase) * 0.55F;
                    float h11 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + (gx + stride)] - seaBase) * 0.55F;
                    float h01 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + gx] - seaBase) * 0.55F;

                    // 裁剪到星盘圆域内
                    if (Math.hypot(wx + 2.0F, wz + 2.0F) > 42.5F) continue;

                    if (k == DreamAtlasTerrainSampler.KIND_SEA) {
                        float wave = Mth.sin(time * 0.08F + wx * 0.14F + wz * 0.11F) * 0.35F;
                        float[] p0 = ctx.project(wx * 0.85F, wave, wz * 0.85F);
                        float[] p1 = ctx.project(wx2 * 0.85F, wave, wz * 0.85F);
                        float[] p3 = ctx.project(wx * 0.85F, wave, wz2 * 0.85F);
                        int seaCol = glitch ? 0x6E1220 : 0x246E9C;
                        ctx.addLine(p0, p1, seaCol, (int) (78 * openProgress), 0.75F);
                        ctx.addLine(p0, p3, seaCol, (int) (78 * openProgress), 0.75F);
                    } else if (k == DreamAtlasTerrainSampler.KIND_FLOATING) {
                        float fy = Math.max(8.0F, h00 + 2.0F);
                        float[] p0 = ctx.project(wx * 0.85F, fy, wz * 0.85F);
                        float[] p1 = ctx.project(wx2 * 0.85F, fy, wz * 0.85F);
                        float[] p2 = ctx.project(wx2 * 0.85F, fy, wz2 * 0.85F);
                        float[] p3 = ctx.project(wx * 0.85F, fy, wz2 * 0.85F);
                        int fltCol = glitch ? 0xFF3248 : 0xC69BFF;
                        ctx.addQuad(p0, p1, p2, p3, fltCol, (int) (68 * openProgress));
                        ctx.addGlowLine(p0, p1, fltCol, (int) (185 * openProgress), 0.9F);
                        ctx.addLine(p0, p3, fltCol, (int) (165 * openProgress), 0.9F);
                        // 垂坠星丝连接海面
                        if (((gx + gz) & 7) == 0) {
                            float[] pb = ctx.project(wx * 0.85F, 0.0F, wz * 0.85F);
                            ctx.addLine(p0, pb, fltCol, (int) (58 * openProgress), 0.7F);
                        }
                    } else {
                        float[] p0 = ctx.project(wx * 0.85F, h00, wz * 0.85F);
                        float[] p1 = ctx.project(wx2 * 0.85F, h10, wz * 0.85F);
                        float[] p2 = ctx.project(wx2 * 0.85F, h11, wz2 * 0.85F);
                        float[] p3 = ctx.project(wx * 0.85F, h01, wz2 * 0.85F);
                        int landCol = glitch ? 0xAA2034 : 0x62E2E8;
                        int fa = (int) (Mth.clamp(24 + h00 * 3.0F, 18, 72) * openProgress);
                        ctx.addQuad(p0, p1, p2, p3, landCol, fa);
                        ctx.addLine(p0, p1, landCol, (int) (132 * openProgress), 0.85F);
                        ctx.addLine(p0, p3, landCol, (int) (132 * openProgress), 0.85F);
                    }
                }
            }
        } else {
            // 非魂渊或尚未扫描完成：绘制呼吸梦雾星环占位
            for (int r = 12; r <= 36; r += 12) {
                float[] prev = null;
                for (int i = 0; i <= 24; i++) {
                    float a = (float) (i * Math.PI * 2.0 / 24.0) + time * 0.01F * (r == 24 ? -1 : 1);
                    float yy = Mth.sin(a * 3.0F + time * 0.06F) * 2.2F;
                    float[] p = ctx.project(Mth.cos(a) * r, yy, Mth.sin(a) * r);
                    if (prev != null) ctx.addLine(prev, p, colSecondary, (int) (90 * openProgress), 0.9F);
                    prev = p;
                }
            }
        }

        // 玩家中心金白菱晶 + 朝向视锥箭头
        float pyOff = (float) Mth.clamp((playerY - seaBase) * 0.55, -2.0, 26.0);
        float[] pp = ctx.project(0, pyOff + 1.5F, 0);
        ctx.addDiamond(pp[0], pp[1], pp[2] - 0.5F, 4.0F * cam.zoom, glitch ? 0xFF5266 : 0xFFF2B2, (int) (245 * openProgress));
        float fwdRad = playerYawDeg * Mth.DEG_TO_RAD;
        float fx = -Mth.sin(fwdRad);
        float fz = Mth.cos(fwdRad);
        float[] pf = ctx.project(fx * 9.5F, pyOff + 1.5F, fz * 9.5F);
        ctx.addGlowLine(pp, pf, glitch ? 0xFF5060 : 0xFFE996, (int) (210 * openProgress), 1.3F);

        // 朝向目标圣殿的 3D 拱形苍月星轨光束
        if (inAbyss && targetPos != null) {
            double dx = targetPos.getX() + 0.5 - playerX;
            double dz = targetPos.getZ() + 0.5 - playerZ;
            double dist = Math.hypot(dx, dz);
            if (dist > 1.0) {
                float ux = (float) (dx / dist);
                float uz = (float) (dz / dist);
                float beamLen = (float) Mth.clamp(dist * 0.35, 14.0, 39.0);
                float tx = ux * beamLen;
                float tz = uz * beamLen;
                int segs = 14;
                float[] prev = null;
                int beamCol = glitch ? 0xFF283E : 0xA8F6FF;
                for (int i = 0; i <= segs; i++) {
                    float t = i / (float) segs;
                    float archY = Mth.sin(t * Mth.PI) * 16.0F + Mth.lerp(t, pyOff + 1.5F, 4.0F);
                    float[] pt = ctx.project(tx * t, archY, tz * t);
                    if (prev != null) {
                        ctx.addGlowLine(prev, pt, beamCol, (int) (210 * openProgress), 1.25F);
                    }
                    prev = pt;
                }
                // 远端苍月星标
                float pulse = 4.2F + 1.4F * Mth.sin(time * 0.16F);
                float[] end = ctx.project(tx, 4.0F, tz);
                ctx.addDiamond(end[0], end[1], end[2] - 1.0F, pulse * Mth.clamp(cam.zoom, 0.7F, 1.5F),
                        glitch ? 0xFF3A4E : 0xE6F8FF, (int) (245 * openProgress));
                // 竖直指引光柱
                float[] endTop = ctx.project(tx, 22.0F, tz);
                ctx.addGlowLine(end, endTop, glitch ? 0xFF2A40 : 0xD2A6FF, (int) (175 * openProgress), 1.1F);
            }
        }

        if (glitch) {
            drawGlitchEye(ctx, 0, 10.0F, 0, 17.5F, openProgress);
        }

        ctx.flush(g);
        g.disableScissor();
    }

    /**
     * ② 渲染 V3「寂梦万法神殿」完整 10 模块 3D 星轨全息模式。
     * 返回 projectedMarkers 供全屏界面进行 3D 标签绘制与鼠标悬停拾取。
     */
    public static List<ProjectedMarker> renderSanctumMode(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            CameraState cam,
            float time,
            float openProgress,
            int tierFilter,
            int hoveredModuleIndex,
            boolean glitch,
            @Nullable double[] playerLocalPos
    ) {
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 神殿坐标范围 X∈[-25,49](宽74), Z∈[-52,60](长112), Y∈[-5,32](高37) -> 居中偏移 (12, 12, 4)
        float cxShift = 12.0F;
        float cyShift = 12.0F;
        float czShift = 4.0F;
        float baseScale = Math.min(vw, vh) / 140.0F;

        ProjCtx ctx = new ProjCtx(vx + vw * 0.5F, vy + vh * 0.52F, baseScale, cam, time, glitch, 1.0F);
        int ringPrimary = glitch ? 0xFF283C : 0x7CE8FF;
        int ringSecondary = glitch ? 0xCC182B : 0xC896FF;
        drawAstrolabeBase(ctx, 64.0F, -18.0F, ringPrimary, ringSecondary, openProgress * 0.92F);

        // 1) 渲染 10 个模块
        for (int i = 0; i < MODULES.length; i++) {
            ModuleDef m = MODULES[i];
            boolean focused = (tierFilter == 0 || m.tier == tierFilter);
            boolean hovered = (i == hoveredModuleIndex);
            float focusMul = hovered ? 1.35F : (focused ? 1.0F : 0.24F);
            int rgb = glitch ? 0xFF2840 : m.colorRgb;

            float x0 = m.x0 - cxShift, x1 = m.x1 - cxShift;
            float y0 = m.floorY - cyShift, y1 = m.y1 - cyShift;
            float z0 = m.z0 - czShift, z1 = m.z1 - czShift;
            float mcx = (x0 + x1) * 0.5F;
            float mcz = (z0 + z1) * 0.5F;

            int faceA = (int) Mth.clamp((hovered ? 68 : 28) * focusMul * openProgress, 4, 92);
            int edgeA = (int) Mth.clamp((hovered ? 250 : 178) * focusMul * openProgress, 24, 255);
            float ew = hovered ? 1.9F : (focused ? 1.25F : 0.75F);

            if (m.octagonal) {
                // 顶层八角苍月星门殿
                drawOctagonPrism(ctx, mcx, y0, mcz, 13.0F, 9.0F, rgb, faceA, edgeA, ew);
                drawFloatingSpire(ctx, mcx, y0, mcz, 7.5F, 8.5F, rgb, (int) (135 * focusMul * openProgress));
                // 8 派系光柱
                for (int f = 0; f < 8; f++) {
                    float a = (float) (f * Math.PI * 0.25);
                    float fx = mcx + Mth.cos(a) * 9.5F;
                    float fz = mcz + Mth.sin(a) * 9.5F;
                    int fc = glitch ? 0xFF2E48 : FACTION_COLORS[f];
                    ctx.addGlowLine(ctx.project(fx, y0, fz), ctx.project(fx, y0 + 10.5F, fz),
                            fc, (int) (190 * focusMul * openProgress), focused ? 1.25F : 0.7F);
                }
                // 中央苍月双环星门
                float gy = y0 + 5.5F;
                float[] prev = null;
                for (int s = 0; s <= 18; s++) {
                    float a = (float) (s * Math.PI * 2.0 / 18.0) + time * 0.04F;
                    float[] p = ctx.project(mcx + Mth.cos(a) * 4.2F, gy + Mth.sin(a) * 4.2F, mcz);
                    if (prev != null) ctx.addGlowLine(prev, p, glitch ? 0xFF4456 : 0xFFE9A8, (int) (235 * focusMul * openProgress), 1.4F);
                    prev = p;
                }
            } else {
                drawHoloBox(ctx, x0, y0, z0, x1, y1, z1, rgb, faceA, edgeA, ew, focused);
                if (m.floating) {
                    float span = Math.min(x1 - x0, z1 - z0) * 0.32F;
                    drawFloatingSpire(ctx, mcx, y0, mcz, span, m.tier == 3 ? 6.5F : 5.8F, rgb,
                            (int) (115 * focusMul * openProgress));
                }
                // 特殊建筑特征线框
                if (m.id.equals("gate")) {
                    // 双禁飞尖塔 + 凌空星轨飞拱天阶
                    drawHoloBox(ctx, x0 + 1, y0, z0 + 18, x0 + 7, y1 + 4, z0 + 26, rgb, faceA, edgeA, 1.0F, false);
                    drawHoloBox(ctx, x1 - 7, y0, z0 + 18, x1 - 1, y1 + 4, z0 + 26, rgb, faceA, edgeA, 1.0F, false);
                    // 斜升天阶（从 y=-1 升到 y=10）
                    ctx.addGlowLine(ctx.project(mcx - 3, y0 + 1, z0 + 17), ctx.project(mcx - 3, 10 - cyShift, z0 + 6),
                            glitch ? 0xFF3E56 : 0x9EF4FF, (int) (210 * focusMul * openProgress), 1.25F);
                    ctx.addGlowLine(ctx.project(mcx + 3, y0 + 1, z0 + 17), ctx.project(mcx + 3, 10 - cyShift, z0 + 6),
                            glitch ? 0xFF3E56 : 0x9EF4FF, (int) (210 * focusMul * openProgress), 1.25F);
                } else if (m.id.equals("nave")) {
                    // 双层回廊中线环
                    drawHoloBox(ctx, x0 + 2, y0 + 5.5F, z0 + 2, x1 - 2, y0 + 5.8F, z1 - 2, rgb, 0,
                            (int) (130 * focusMul * openProgress), 0.9F, false);
                } else if (m.id.equals("rituals")) {
                    // 主祭坛核心光柱
                    ctx.addGlowLine(ctx.project(mcx, y0, mcz), ctx.project(mcx, y0 + 8.5F, mcz),
                            glitch ? 0xFF3044 : 0xD8A2FF, (int) (220 * focusMul * openProgress), 1.35F);
                } else if (m.id.equals("alchemy")) {
                    // 女巫秘酿坩埚光柱
                    ctx.addGlowLine(ctx.project(mcx, y0, mcz), ctx.project(mcx, y0 + 7.5F, mcz),
                            glitch ? 0xFF3044 : 0x6BFFB8, (int) (220 * focusMul * openProgress), 1.35F);
                } else if (m.glassDome) {
                    // 观星台星象玻璃穹顶弧线
                    for (int k = 0; k < 4; k++) {
                        float a = (float) (k * Math.PI * 0.25);
                        float[] prev = null;
                        for (int s = 0; s <= 10; s++) {
                            float th = (float) (s * Math.PI / 10.0);
                            float r = 7.2F * Mth.sin(th);
                            float ry = y0 + 6.5F + 6.0F * Mth.cos(th);
                            float[] pt = ctx.project(mcx + Mth.cos(a) * r, ry, mcz + Mth.sin(a) * r);
                            if (prev != null) ctx.addLine(prev, pt, rgb, (int) (160 * focusMul * openProgress), 0.9F);
                            prev = pt;
                        }
                    }
                }
            }

            float[] mp = ctx.project(mcx, (y0 + y1) * 0.5F + 2.0F, mcz);
            ctx.markers.add(new ProjectedMarker("module", i, m.tier, m.id, mp[0], mp[1], mp[2], focused));
        }

        // 2) 渲染 3 道封印光幕（未破除高亮流动屏障，已破除淡虚线）
        for (int t = 0; t < 3; t++) {
            boolean intact = !DreamAtlasTerrainSampler.barrierSeen[t] || DreamAtlasTerrainSampler.barrierIntact[t];
            boolean focused = (tierFilter == 0 || tierFilter == t + 1);
            net.minecraft.core.BlockPos bc = DreamAtlasTerrainSampler.BARRIER_CENTERS[t];
            float bx = bc.getX() - cxShift;
            float by = bc.getY() - cyShift;
            float bz = bc.getZ() - czShift;
            float hw = t == 0 ? 4.2F : 2.6F;
            float hh = 3.2F;
            int col = glitch ? 0xFF2236 : (t == 0 ? 0x5CE0FF : (t == 1 ? 0xC66BFF : 0xFFDA68));
            float[] p0 = ctx.project(bx - hw, by - hh, bz);
            float[] p1 = ctx.project(bx + hw, by - hh, bz);
            float[] p2 = ctx.project(bx + hw, by + hh, bz);
            float[] p3 = ctx.project(bx - hw, by + hh, bz);
            if (intact) {
                float pulse = 0.72F + 0.25F * Mth.sin(time * 0.14F + t);
                ctx.addQuad(p0, p1, p2, p3, col, (int) (115 * pulse * (focused ? 1.0F : 0.3F) * openProgress));
                ctx.addGlowLine(p0, p1, col, (int) (220 * openProgress), 1.3F);
                ctx.addGlowLine(p2, p3, col, (int) (220 * openProgress), 1.3F);
            } else {
                ctx.addLine(p0, p2, 0x8CE8FF, (int) (55 * openProgress), 0.7F);
                ctx.addLine(p1, p3, 0x8CE8FF, (int) (55 * openProgress), 0.7F);
            }
        }

        // 3) 渲染 6 根封印印柱信标
        for (int t = 0; t < 3; t++) {
            for (int i = 0; i < 2; i++) {
                boolean lit = DreamAtlasTerrainSampler.nodeLit[t][i];
                net.minecraft.core.BlockPos np = DreamAtlasTerrainSampler.NODE_OFFSETS[t][i];
                float nx = np.getX() - cxShift;
                float ny = np.getY() - cyShift;
                float nz = np.getZ() - czShift;
                int col = glitch ? 0xFF3248 : (lit ? 0x9EFBFF : 0xF09EFF);
                float[] base = ctx.project(nx, ny, nz);
                float[] top = ctx.project(nx, ny + (lit ? 13.0F : 9.0F + 2.0F * Mth.sin(time * 0.16F + t + i)), nz);
                ctx.addGlowLine(base, top, col, (int) (235 * openProgress), lit ? 1.6F : 1.25F);
                float r = (lit ? 4.2F : 3.2F + 0.9F * Mth.sin(time * 0.2F + t + i)) * Mth.clamp(cam.zoom, 0.75F, 1.35F);
                ctx.addDiamond(base[0], base[1], base[2] - 0.8F, r, col, (int) (245 * openProgress));
                ctx.markers.add(new ProjectedMarker("node", t * 2 + i, t + 1, "t" + (t + 1) + "_" + i, base[0], base[1], base[2], lit));
            }
        }

        // 4) 玩家实时 3D 金色菱晶位置
        if (playerLocalPos != null) {
            float px = (float) playerLocalPos[0] - cxShift;
            float py = (float) playerLocalPos[1] - cyShift;
            float pz = (float) playerLocalPos[2] - czShift;
            if (Math.abs(px) < 65 && Math.abs(pz) < 80) {
                float[] p0 = ctx.project(px, py + 1.5F, pz);
                float[] p1 = ctx.project(px, py + 11.0F, pz);
                ctx.addGlowLine(p0, p1, glitch ? 0xFF4C60 : 0xFFF2AA, (int) (210 * openProgress), 1.3F);
                ctx.addDiamond(p0[0], p0[1], p0[2] - 1.2F, 4.6F * Mth.clamp(cam.zoom, 0.75F, 1.4F),
                        glitch ? 0xFF6070 : 0xFFF7CA, (int) (255 * openProgress));
            }
        }

        if (glitch) {
            drawGlitchEye(ctx, 0, 11.0F, 0, 26.0F, openProgress);
        }

        ctx.flush(g);
        g.disableScissor();
        return ctx.markers;
    }

    private static void drawOctagonPrism(ProjCtx ctx, float cx, float y0, float cz, float r, float h,
                                         int rgb, int faceA, int edgeA, float ew) {
        int sides = 8;
        float[][] bot = new float[sides][];
        float[][] top = new float[sides][];
        for (int i = 0; i < sides; i++) {
            float a = (float) (i * Math.PI * 0.25 + Math.PI * 0.125);
            bot[i] = ctx.project(cx + Mth.cos(a) * r, y0, cz + Mth.sin(a) * r);
            top[i] = ctx.project(cx + Mth.cos(a) * r, y0 + h, cz + Mth.sin(a) * r);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            ctx.addQuad(bot[i], bot[j], top[j], top[i], rgb, faceA);
            ctx.addGlowLine(bot[i], bot[j], rgb, edgeA, ew);
            ctx.addGlowLine(top[i], top[j], rgb, edgeA, ew);
            ctx.addLine(bot[i], top[i], rgb, edgeA, Math.max(0.8F, ew * 0.75F));
        }
    }
}
