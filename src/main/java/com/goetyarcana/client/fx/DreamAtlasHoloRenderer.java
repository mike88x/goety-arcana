package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 「活体梦渊星图」纯原生 3D 星轨全息渲染引擎（V3.3 热修 + 苍月双螺旋通天星塔 V4 全息）
 * - 根治第一人称半透明 Z-Buffer 互吞 Bug：使用 HoloTranslucentRenderType (COLOR_WRITE, NO_CULL,
 *   TRANSLUCENT_TRANSPARENCY, LEQUAL_DEPTH_TEST, RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
 * - 零 Mixin / 零自定义 Shader / 零自发光渲染层 / 零关混色 / 零加法透明
 * - 全屏沙盘与第一人称捧持同步升级为「苍月双螺旋通天星塔」（中央裂隙光井 + DNA 双螺旋 +
 *   5 座圆形/八角/球穹悬挑殿翼 + 倾斜残破苍月星环 + 塔巅 8 派系星冠）
 */
public final class DreamAtlasHoloRenderer {

    private static final ResourceLocation TEX_HOLO_WHITE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_holo_white.png");

    /** 仅写颜色、不写深度缓冲的纯原生半透明 RenderType（同主工程 VoidArcRenderType 原理，彻底消除全息互吞）。 */
    public static final class HoloTranslucentRenderType extends RenderType {
        private HoloTranslucentRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                          int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                          Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        public static RenderType create(ResourceLocation texture) {
            return RenderType.create(
                    "goetyarcana_dream_atlas_holo",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1024,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            );
        }
    }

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

    /** V4 双螺旋通天星塔 9 模块精确定义（相对 base 原点 (20,42,20) 居中）。 */
    public record ModuleDef(
            String id, int tier,
            float cx, float fy, float cz, float radius, float height,
            int colorRgb, int shape // 0=helix, 1=round, 2=oct, 3=glassDome, 4=crown
    ) {}

    public static final ModuleDef[] MODULES = {
            new ModuleDef("base",           1,  20.0F,  1.0F, 20.0F, 17.0F, 22.0F, 0x66D2FF, 0),
            new ModuleDef("mid1",           2,  20.0F, 24.0F, 20.0F, 13.5F, 24.0F, 0x8CE8FF, 0),
            new ModuleDef("rituals",        2, -15.0F, 34.0F, 20.0F, 12.8F, 16.0F, 0xC896FF, 1),
            new ModuleDef("alchemy",        2,  54.0F, 40.0F, 20.0F, 11.2F, 15.0F, 0x6BF0B4, 2),
            new ModuleDef("archive_armory", 2,  20.0F, 36.0F, 53.0F, 10.6F, 17.0F, 0xF0C87A, 1),
            new ModuleDef("mid2",           3,  20.0F, 48.0F, 20.0F, 11.0F, 24.0F, 0xB8DCFF, 0),
            new ModuleDef("observatory",    3,  -8.0F, 58.0F, 20.0F,  8.8F, 14.0F, 0x7CEBFF, 3),
            new ModuleDef("reliquary",      3,  48.0F, 66.0F, 20.0F,  8.8F, 14.0F, 0xD69BFF, 2),
            new ModuleDef("crown",          4,  20.0F, 80.0F, 20.0F, 14.2F, 15.0F, 0xFFE38E, 4)
    };

    private static final int[] FACTION_COLORS = {
            0x8CE0FF, 0xB87EFF, 0xFF7B42, 0x74D86C,
            0x62D8C8, 0xC892FF, 0x4EA6B8, 0x9EEBFF
    };

    public record ProjectedMarker(String kind, int index, int tier, String id, float sx, float sy, float depth, boolean active) {}

    private static final class DrawQuad {
        final float x0, y0, x1, y1, x2, y2, x3, y3;
        final int r, g, b, a;
        final float depth;
        DrawQuad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                 int r, int g, int b, int a, float depth) {
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
            this.x2 = x2; this.y2 = y2; this.x3 = x3; this.y3 = y3;
            this.r = r; this.g = g; this.b = b; this.a = a; this.depth = depth;
        }
    }

    private static final class DrawLine {
        final float x0, y0, x1, y1, width;
        final int r, g, b, a;
        final float depth;
        DrawLine(float x0, float y0, float x1, float y1, float width, int r, int g, int b, int a, float depth) {
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
            this.width = width; this.r = r; this.g = g; this.b = b; this.a = a; this.depth = depth;
        }
    }

    private static final class ProjCtx {
        final float cx, cy, scale, fov, sinY, cosY, sinP, cosP, time;
        final boolean glitch;
        final List<DrawQuad> quads = new ArrayList<>(1024);
        final List<DrawLine> lines = new ArrayList<>(1400);
        final List<ProjectedMarker> markers = new ArrayList<>(24);

        ProjCtx(float cx, float cy, float scale, CameraState cam, float time, boolean glitch) {
            this.cx = cx + cam.panX;
            this.cy = cy + cam.panY;
            this.scale = scale * cam.zoom;
            this.fov = 290.0F;
            float yr = cam.yawDeg * Mth.DEG_TO_RAD;
            float pr = cam.pitchDeg * Mth.DEG_TO_RAD;
            this.sinY = Mth.sin(yr); this.cosY = Mth.cos(yr);
            this.sinP = Mth.sin(pr); this.cosP = Mth.cos(pr);
            this.time = time; this.glitch = glitch;
        }

        float[] project(float x, float y, float z) {
            if (glitch) {
                float tear = Mth.sin(time * 2.4F + y * 0.45F + z * 0.19F);
                if (tear > 0.72F) x += tear * 4.2F;
                y += Mth.cos(time * 1.9F + x * 0.23F) * 0.9F;
            }
            float rx = x * cosY - z * sinY;
            float rz = x * sinY + z * cosY;
            float ry = y * cosP - rz * sinP;
            float depth = y * sinP + rz * cosP;
            float persp = fov / Math.max(45.0F, fov + depth * 0.85F);
            return new float[]{cx + rx * scale * persp, cy - ry * scale * persp, depth};
        }

        void addQuad(float[] p0, float[] p1, float[] p2, float[] p3, int rgb, int alpha) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25F;
            quads.add(new DrawQuad(p0[0], p0[1], p1[0], p1[1], p2[0], p2[1], p3[0], p3[1],
                    (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha, d));
        }

        void addLine(float[] p0, float[] p1, int rgb, int alpha, float width) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2]) * 0.5F;
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], width,
                    (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha, d));
        }

        void addGlowLine(float[] p0, float[] p1, int rgb, int alpha, float coreW) {
            if (alpha <= 1) return;
            float d = (p0[2] + p1[2]) * 0.5F;
            int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], coreW * 2.4F, r, g, b, Math.max(8, alpha / 4), d + 0.05F));
            lines.add(new DrawLine(p0[0], p0[1], p1[0], p1[1], coreW,
                    Math.min(255, r + 35), Math.min(255, g + 35), Math.min(255, b + 35), alpha, d));
        }

        void addDiamond(float sx, float sy, float depth, float r, int rgb, int alpha) {
            quads.add(new DrawQuad(sx, sy - r, sx + r, sy, sx, sy + r, sx - r, sy,
                    (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha, depth));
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
                float dx = l.x1 - l.x0, dy = l.y1 - l.y0;
                float len = (float) Math.hypot(dx, dy);
                if (len < 0.01F) continue;
                float nx = (-dy / len) * (l.width * 0.5F), ny = (dx / len) * (l.width * 0.5F);
                vc.vertex(mat, l.x0 + nx, l.y0 + ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x1 + nx, l.y1 + ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x1 - nx, l.y1 - ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
                vc.vertex(mat, l.x0 - nx, l.y0 - ny, 0).color(l.r, l.g, l.b, l.a).endVertex();
            }
            g.flush();
        }
    }

    private DreamAtlasHoloRenderer() {}

    // ==========================================================================
    //  全屏 2D 投影渲染管线（供 DreamAtlasScreen 使用）
    // ==========================================================================
    private static void drawAstrolabe2D(ProjCtx ctx, float radius, float baseY, int c1, int c2, float aScale) {
        int segs = 36;
        float r1 = ctx.time * 0.008F, r2 = -ctx.time * 0.012F;
        for (int i = 0; i < segs; i++) {
            float a0 = r1 + (float) (i * Math.PI * 2.0 / segs);
            float a1 = r1 + (float) ((i + 1) * Math.PI * 2.0 / segs);
            ctx.addLine(ctx.project(Mth.cos(a0) * radius, baseY, Mth.sin(a0) * radius),
                    ctx.project(Mth.cos(a1) * radius, baseY, Mth.sin(a1) * radius),
                    c1, (int) (102 * aScale), i % 3 == 0 ? 1.5F : 0.9F);
            if (i % 2 == 0) {
                float b0 = r2 + (float) (i * Math.PI * 2.0 / segs);
                float b1 = r2 + (float) ((i + 1) * Math.PI * 2.0 / segs);
                ctx.addLine(ctx.project(Mth.cos(b0) * radius * 0.7F, baseY - 1, Mth.sin(b0) * radius * 0.7F),
                        ctx.project(Mth.cos(b1) * radius * 0.7F, baseY - 1, Mth.sin(b1) * radius * 0.7F),
                        c2, (int) (76 * aScale), 0.9F);
            }
        }
    }

    private static void drawCylPrism2D(ProjCtx ctx, float cx, float y0, float cz, float r, float h, int sides,
                                       int rgb, int faceA, int edgeA, float ew, boolean dome) {
        float[][] bot = new float[sides][];
        float[][] top = new float[sides][];
        for (int i = 0; i < sides; i++) {
            float a = (float) (i * Math.PI * 2.0 / sides);
            bot[i] = ctx.project(cx + Mth.cos(a) * r, y0, cz + Mth.sin(a) * r);
            top[i] = ctx.project(cx + Mth.cos(a) * r, y0 + h * 0.62F, cz + Mth.sin(a) * r);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            ctx.addQuad(bot[i], bot[j], top[j], top[i], rgb, faceA);
            ctx.addGlowLine(bot[i], bot[j], rgb, edgeA, ew);
            ctx.addGlowLine(top[i], top[j], rgb, edgeA, ew);
            if (i % (sides > 10 ? 2 : 1) == 0) ctx.addLine(bot[i], top[i], rgb, edgeA, Math.max(0.75F, ew * 0.75F));
        }
        if (dome) {
            float[] apex = ctx.project(cx, y0 + h, cz);
            for (int i = 0; i < sides; i += 2) ctx.addLine(top[i], apex, rgb, edgeA, 0.9F);
        }
    }

    private static void drawGlitchEye2D(ProjCtx ctx, float x, float y, float z, float size, float aScale) {
        float open = 0.44F + 0.32F * Mth.sin(ctx.time * 0.14F);
        float[] prevU = null, prevD = null;
        float rot = ctx.time * 0.04F;
        for (int i = 0; i <= 18; i++) {
            float t = (i / 18.0F) * 2.0F - 1.0F;
            float ex = t * size, ey = (1.0F - t * t) * size * open, ez = Mth.sin(t * 2.2F + rot) * size * 0.16F;
            float[] up = ctx.project(x + ex, y + ey, z + ez);
            float[] dn = ctx.project(x + ex, y - ey, z - ez);
            if (prevU != null) {
                ctx.addGlowLine(prevU, up, 0xFF283C, (int) (235 * aScale), 1.5F);
                ctx.addGlowLine(prevD, dn, 0xFF1A30, (int) (235 * aScale), 1.5F);
            }
            prevU = up; prevD = dn;
        }
        ctx.addGlowLine(ctx.project(x, y + size * open * 0.72F, z), ctx.project(x, y - size * open * 0.72F, z),
                0xFFFFD8DE, (int) (245 * aScale), 1.8F);
    }

    public static void renderTerrainMode(
            GuiGraphics g, int vx, int vy, int vw, int vh, CameraState cam, float time,
            float openProgress, boolean glitch, double playerX, double playerY, double playerZ,
            float playerYawDeg, @Nullable BlockPos targetPos, boolean inAbyss
    ) {
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ProjCtx ctx = new ProjCtx(vx + vw * 0.5F, vy + vh * 0.53F, Math.min(vw, vh) / 96.0F, cam, time, glitch);
        int c1 = glitch ? 0xFF283C : 0x7CE8FF, c2 = glitch ? 0xCC182B : 0xB88CFF;
        drawAstrolabe2D(ctx, 42.0F, -10.0F, c1, c2, openProgress);

        int n = DreamAtlasTerrainSampler.GRID_SIZE, stride = 2, seaBase = 62;
        if (DreamAtlasTerrainSampler.hasValidGrid() && inAbyss) {
            float offX = (float) (DreamAtlasTerrainSampler.getCenterBlockX() - playerX);
            float offZ = (float) (DreamAtlasTerrainSampler.getCenterBlockZ() - playerZ);
            for (int gz = 0; gz < n - stride; gz += stride) {
                for (int gx = 0; gx < n - stride; gx += stride) {
                    int idx = gz * n + gx;
                    byte k = DreamAtlasTerrainSampler.cellKind[idx];
                    if (k == DreamAtlasTerrainSampler.KIND_EMPTY) continue;
                    float wx = (gx - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offX;
                    float wz = (gz - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offZ;
                    if (Math.hypot(wx + 2, wz + 2) > 42.0F) continue;
                    float wx2 = wx + stride * DreamAtlasTerrainSampler.STEP, wz2 = wz + stride * DreamAtlasTerrainSampler.STEP;
                    float h00 = (DreamAtlasTerrainSampler.topHeight[idx] - seaBase) * 0.55F;
                    float h10 = (DreamAtlasTerrainSampler.topHeight[gz * n + (gx + stride)] - seaBase) * 0.55F;
                    float h11 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + (gx + stride)] - seaBase) * 0.55F;
                    float h01 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + gx] - seaBase) * 0.55F;
                    if (k == DreamAtlasTerrainSampler.KIND_SEA) {
                        float wv = Mth.sin(time * 0.08F + wx * 0.14F + wz * 0.11F) * 0.35F;
                        int sc = glitch ? 0x6E1220 : 0x246E9C;
                        ctx.addLine(ctx.project(wx * 0.85F, wv, wz * 0.85F), ctx.project(wx2 * 0.85F, wv, wz * 0.85F), sc, (int) (78 * openProgress), 0.75F);
                        ctx.addLine(ctx.project(wx * 0.85F, wv, wz * 0.85F), ctx.project(wx * 0.85F, wv, wz2 * 0.85F), sc, (int) (78 * openProgress), 0.75F);
                    } else if (k == DreamAtlasTerrainSampler.KIND_FLOATING) {
                        float fy = Math.max(8.0F, h00 + 2.0F);
                        int fc = glitch ? 0xFF3248 : 0xC69BFF;
                        float[] p0 = ctx.project(wx * 0.85F, fy, wz * 0.85F), p1 = ctx.project(wx2 * 0.85F, fy, wz * 0.85F);
                        float[] p2 = ctx.project(wx2 * 0.85F, fy, wz2 * 0.85F), p3 = ctx.project(wx * 0.85F, fy, wz2 * 0.85F);
                        ctx.addQuad(p0, p1, p2, p3, fc, (int) (68 * openProgress));
                        ctx.addGlowLine(p0, p1, fc, (int) (185 * openProgress), 0.9F);
                    } else {
                        int lc = glitch ? 0xAA2034 : 0x62E2E8;
                        float[] p0 = ctx.project(wx * 0.85F, h00, wz * 0.85F), p1 = ctx.project(wx2 * 0.85F, h10, wz * 0.85F);
                        float[] p2 = ctx.project(wx2 * 0.85F, h11, wz2 * 0.85F), p3 = ctx.project(wx * 0.85F, h01, wz2 * 0.85F);
                        ctx.addQuad(p0, p1, p2, p3, lc, (int) (36 * openProgress));
                        ctx.addLine(p0, p1, lc, (int) (132 * openProgress), 0.85F);
                    }
                }
            }
        }
        float pyOff = (float) Mth.clamp((playerY - seaBase) * 0.55, -2.0, 26.0);
        float[] pp = ctx.project(0, pyOff + 1.5F, 0);
        ctx.addDiamond(pp[0], pp[1], pp[2] - 0.5F, 4.0F * cam.zoom, glitch ? 0xFF5266 : 0xFFF2B2, (int) (245 * openProgress));
        if (inAbyss && targetPos != null) {
            double dx = targetPos.getX() + 0.5 - playerX, dz = targetPos.getZ() + 0.5 - playerZ;
            double dist = Math.hypot(dx, dz);
            if (dist > 1.0) {
                float tx = (float) (dx / dist * Math.min(dist * 0.85, 38.0));
                float tz = (float) (dz / dist * Math.min(dist * 0.85, 38.0));
                float[] prev = null;
                for (int i = 0; i <= 14; i++) {
                    float t = i / 14.0F;
                    float[] pt = ctx.project(tx * t, Mth.sin(t * Mth.PI) * 16.0F + pyOff + 1.5F, tz * t);
                    if (prev != null) ctx.addGlowLine(prev, pt, glitch ? 0xFF283E : 0xA8F6FF, (int) (210 * openProgress), 1.25F);
                    prev = pt;
                }
                float[] end = ctx.project(tx, pyOff + 1.5F, tz);
                ctx.addDiamond(end[0], end[1], end[2] - 1.0F, 4.5F, glitch ? 0xFF3A4E : 0xE6F8FF, (int) (245 * openProgress));
            }
        }
        if (glitch) drawGlitchEye2D(ctx, 0, 10.0F, 0, 18.0F, openProgress);
        ctx.flush(g);
        g.disableScissor();
    }

    public static List<ProjectedMarker> renderSanctumMode(
            GuiGraphics g, int vx, int vy, int vw, int vh, CameraState cam, float time,
            float openProgress, int tierFilter, int hoveredModuleIndex, boolean glitch, @Nullable double[] playerLocalPos
    ) {
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float cxS = 20.0F, cyS = 44.0F, czS = 20.0F;
        ProjCtx ctx = new ProjCtx(vx + vw * 0.5F, vy + vh * 0.55F, Math.min(vw, vh) / 138.0F, cam, time, glitch);
        drawAstrolabe2D(ctx, 56.0F, -45.0F, glitch ? 0xFF283C : 0x7CE8FF, glitch ? 0xCC182B : 0xC896FF, openProgress);

        // 中央裂隙光井 + DNA 双螺旋主臂
        ctx.addGlowLine(ctx.project(0, -42, 0), ctx.project(0, 40, 0), glitch ? 0xFF2A42 : 0x7CE8FF, (int) (185 * openProgress), 1.5F);
        float[] prevA = null, prevB = null;
        for (int i = 0; i <= 54; i++) {
            float t = i / 54.0F;
            float ang = (float) (Math.PI * 0.5 + t * Math.PI * 4.5);
            float rad = Mth.lerp(t, 13.8F, 9.2F);
            float yy = Mth.lerp(t, -42.0F, 36.0F);
            float[] pA = ctx.project(Mth.cos(ang) * rad, yy, Mth.sin(ang) * rad);
            float[] pB = ctx.project(Mth.cos(ang + Mth.PI) * rad, yy, Mth.sin(ang + Mth.PI) * rad);
            if (prevA != null) {
                ctx.addGlowLine(prevA, pA, glitch ? 0xFF344C : 0x9EF4FF, (int) (225 * openProgress), 1.6F);
                ctx.addGlowLine(prevB, pB, glitch ? 0xCC1C32 : 0xC88CFF, (int) (210 * openProgress), 1.35F);
            }
            if (i % 6 == 0) ctx.addLine(pA, pB, glitch ? 0x9E1426 : 0x62B8DC, (int) (95 * openProgress), 0.75F);
            prevA = pA; prevB = pB;
        }
        // 24° 倾斜残破苍月星环
        float[] prevR = null;
        for (int i = 0; i <= 36; i++) {
            float a = (float) (i * Math.PI * 2.0 / 36.0);
            float lx = Mth.cos(a) * 18.0F, lz = Mth.sin(a) * 18.0F;
            float[] pt = ctx.project(lx, 16.0F - lz * Mth.sin(24.0F * Mth.DEG_TO_RAD), lz * Mth.cos(24.0F * Mth.DEG_TO_RAD));
            if (prevR != null && i % 9 != 0) ctx.addGlowLine(prevR, pt, glitch ? 0xFF3850 : 0xB898FF, (int) (185 * openProgress), 1.2F);
            prevR = pt;
        }

        // 9 个螺旋模块（悬挑殿堂 + 标记）
        for (int i = 0; i < MODULES.length; i++) {
            ModuleDef m = MODULES[i];
            boolean focused = (tierFilter == 0 || m.tier == tierFilter);
            boolean hov = (i == hoveredModuleIndex);
            float fm = hov ? 1.35F : (focused ? 1.0F : 0.24F);
            int rgb = glitch ? 0xFF2840 : m.colorRgb;
            float mx = m.cx - cxS, my = m.fy - cyS, mz = m.cz - czS;
            if (m.shape == 1 || m.shape == 3) {
                drawCylPrism2D(ctx, mx, my, mz, m.radius, m.height, 12, rgb, (int) ((hov ? 68 : 28) * fm * openProgress), (int) (195 * fm * openProgress), hov ? 1.8F : 1.15F, true);
            } else if (m.shape == 2) {
                drawCylPrism2D(ctx, mx, my, mz, m.radius, m.height, 8, rgb, (int) ((hov ? 68 : 28) * fm * openProgress), (int) (195 * fm * openProgress), hov ? 1.8F : 1.15F, true);
            } else if (m.shape == 4) {
                drawCylPrism2D(ctx, mx, my, mz, m.radius, 3.0F, 12, rgb, (int) (46 * fm * openProgress), (int) (220 * fm * openProgress), 1.4F, false);
                for (int f = 0; f < 8; f++) {
                    float a = (float) (f * Math.PI * 0.25 + Math.PI * 0.125);
                    float fx = mx + Mth.cos(a) * 11.8F, fz = mz + Mth.sin(a) * 11.8F;
                    ctx.addGlowLine(ctx.project(fx, my, fz), ctx.project(fx, my + 12.0F, fz), glitch ? 0xFF2E48 : FACTION_COLORS[f], (int) (215 * fm * openProgress), 1.25F);
                }
                float[] prevG = null;
                for (int s = 0; s <= 18; s++) {
                    float a = (float) (s * Math.PI * 2.0 / 18.0) + time * 0.04F;
                    float[] pt = ctx.project(mx + Mth.cos(a) * 4.5F, my + 7.5F + Mth.sin(a) * 4.5F, mz);
                    if (prevG != null) ctx.addGlowLine(prevG, pt, glitch ? 0xFF4456 : 0xFFEBA8, (int) (240 * fm * openProgress), 1.5F);
                    prevG = pt;
                }
            }
            float[] mp = ctx.project(mx, my + m.height * 0.55F, mz);
            ctx.markers.add(new ProjectedMarker("module", i, m.tier, m.id, mp[0], mp[1], mp[2], focused));
        }

        // 3 光幕 & 6 印柱
        for (int t = 0; t < 3; t++) {
            BlockPos bc = DreamAtlasTerrainSampler.BARRIER_CENTERS[t];
            int col = glitch ? 0xFF2236 : (t == 0 ? 0x5CE0FF : (t == 1 ? 0xC66BFF : 0xFFDA68));
            float bx = bc.getX() - cxS, by = bc.getY() - cyS, bz = bc.getZ() - czS;
            float[] p0 = ctx.project(bx - 3.5F, by - 3.0F, bz), p1 = ctx.project(bx + 3.5F, by - 3.0F, bz);
            float[] p2 = ctx.project(bx + 3.5F, by + 3.0F, bz), p3 = ctx.project(bx - 3.5F, by + 3.0F, bz);
            if (!DreamAtlasTerrainSampler.barrierSeen[t] || DreamAtlasTerrainSampler.barrierIntact[t]) {
                ctx.addQuad(p0, p1, p2, p3, col, (int) (115 * openProgress));
                ctx.addGlowLine(p0, p1, col, (int) (230 * openProgress), 1.25F);
            }
            for (int i = 0; i < 2; i++) {
                boolean lit = DreamAtlasTerrainSampler.nodeLit[t][i];
                BlockPos np = DreamAtlasTerrainSampler.NODE_OFFSETS[t][i];
                int nc = glitch ? 0xFF3248 : (lit ? 0x9EFBFF : 0xF09EFF);
                float[] base = ctx.project(np.getX() - cxS, np.getY() - cyS, np.getZ() - czS);
                float[] top = ctx.project(np.getX() - cxS, np.getY() - cyS + (lit ? 13 : 9), np.getZ() - czS);
                ctx.addGlowLine(base, top, nc, (int) (235 * openProgress), lit ? 1.55F : 1.2F);
                ctx.addDiamond(base[0], base[1], base[2] - 0.8F, lit ? 4.4F : 3.4F, nc, (int) (245 * openProgress));
                ctx.markers.add(new ProjectedMarker("node", t * 2 + i, t + 1, "t" + (t + 1) + "_" + i, base[0], base[1], base[2], lit));
            }
        }
        if (playerLocalPos != null) {
            float[] pp = ctx.project((float) playerLocalPos[0] - cxS, (float) playerLocalPos[1] - cyS + 1.5F, (float) playerLocalPos[2] - czS);
            ctx.addDiamond(pp[0], pp[1], pp[2] - 1.2F, 4.8F, glitch ? 0xFF6070 : 0xFFF7CA, (int) (255 * openProgress));
        }
        if (glitch) drawGlitchEye2D(ctx, 0, 4.0F, 0, 26.0F, openProgress);
        ctx.flush(g);
        g.disableScissor();
        return ctx.markers;
    }

    // ==========================================================================
    //  第一人称真 3D 渲染管线（使用 COLOR_WRITE 彻底杜绝半透明互吞！）
    // ==========================================================================
    private static final class Holo3DCtx {
        final VertexConsumer vc;
        final Matrix4f mat;
        final Matrix3f nmat;
        final float scale, time;
        final boolean glitch;

        Holo3DCtx(VertexConsumer vc, PoseStack.Pose last, float scale, float time, boolean glitch) {
            this.vc = vc; this.mat = last.pose(); this.nmat = last.normal();
            this.scale = scale; this.time = time; this.glitch = glitch;
        }

        private float[] d(float x, float y, float z) {
            if (glitch) {
                float tear = Mth.sin(time * 2.4F + y * 0.45F + z * 0.19F);
                if (tear > 0.72F) x += tear * 3.8F;
            }
            return new float[]{x * scale, y * scale, z * scale};
        }

        private void v(float x, float y, float z, int r, int g, int b, int a) {
            vc.vertex(mat, x, y, z).color(r, g, b, a).uv(0.5F, 0.5F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(nmat, 0.0F, 1.0F, 0.0F).endVertex();
        }

        void quad3D(float x0, float y0, float z0, float x1, float y1, float z1,
                    float x2, float y2, float z2, float x3, float y3, float z3, int rgb, int a) {
            if (a <= 2) return;
            float[] p0 = d(x0, y0, z0), p1 = d(x1, y1, z1), p2 = d(x2, y2, z2), p3 = d(x3, y3, z3);
            int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
            v(p0[0], p0[1], p0[2], r, g, b, a); v(p1[0], p1[1], p1[2], r, g, b, a);
            v(p2[0], p2[1], p2[2], r, g, b, a); v(p3[0], p3[1], p3[2], r, g, b, a);
        }

        void ribbon3D(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int a, float hw) {
            if (a <= 2) return;
            float[] p0 = d(x0, y0, z0), p1 = d(x1, y1, z1);
            float dx = p1[0] - p0[0], dy = p1[1] - p0[1], dz = p1[2] - p0[2];
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0E-4F) return;
            float tx = dx / len, ty = dy / len, tz = dz / len;
            float rx = Math.abs(ty) > 0.9F ? 1.0F : 0.0F, ry = Math.abs(ty) > 0.9F ? 0.0F : 1.0F;
            float ux = ty * 0.0F - tz * ry, uy = tz * rx - tx * 0.0F, uz = tx * ry - ty * rx;
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (ul < 1.0E-4F) return;
            ux = (ux / ul) * hw; uy = (uy / ul) * hw; uz = (uz / ul) * hw;
            float vx = ty * uz - tz * uy, vy = tz * ux - tx * uz, vz = tx * uy - ty * ux;
            int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
            emitR(p0, p1, ux, uy, uz, r, g, b, a);
            emitR(p0, p1, vx, vy, vz, r, g, b, a);
        }

        private void emitR(float[] p0, float[] p1, float ox, float oy, float oz, int r, int g, int b, int a) {
            v(p0[0] + ox, p0[1] + oy, p0[2] + oz, r, g, b, a);
            v(p1[0] + ox, p1[1] + oy, p1[2] + oz, r, g, b, a);
            v(p1[0] - ox, p1[1] - oy, p1[2] - oz, r, g, b, a);
            v(p0[0] - ox, p0[1] - oy, p0[2] - oz, r, g, b, a);
        }

        void glow3D(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int a, float hw) {
            ribbon3D(x0, y0, z0, x1, y1, z1, rgb, Math.max(12, a / 3), hw * 2.2F);
            int bright = (Math.min(255, ((rgb >> 16) & 255) + 38) << 16)
                    | (Math.min(255, ((rgb >> 8) & 255) + 38) << 8)
                    | Math.min(255, (rgb & 255) + 38);
            ribbon3D(x0, y0, z0, x1, y1, z1, bright, a, hw);
        }

        void octa3D(float cx, float cy, float cz, float rad, int rgb, int a) {
            float[][] ring = {{cx + rad * 0.72F, cy, cz}, {cx, cy, cz + rad * 0.72F}, {cx - rad * 0.72F, cy, cz}, {cx, cy, cz - rad * 0.72F}};
            for (int i = 0; i < 4; i++) {
                float[] p = ring[i], q = ring[(i + 1) & 3];
                quad3D(p[0], p[1], p[2], q[0], q[1], q[2], cx, cy + rad, cz, cx, cy + rad, cz, rgb, a);
                quad3D(q[0], q[1], q[2], p[0], p[1], p[2], cx, cy - rad, cz, cx, cy - rad, cz, rgb, Math.max(12, a - 30));
            }
        }
    }

    private static void drawCyl3D(Holo3DCtx c, float cx, float y0, float cz, float r, float h, int sides, int rgb, int fa, int ea, float hw) {
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / sides), a1 = (float) ((i + 1) * Math.PI * 2.0 / sides);
            float x0 = cx + Mth.cos(a0) * r, z0 = cz + Mth.sin(a0) * r;
            float x1 = cx + Mth.cos(a1) * r, z1 = cz + Mth.sin(a1) * r;
            float yt = y0 + h * 0.65F;
            c.quad3D(x0, y0, z0, x1, y0, z1, x1, yt, z1, x0, yt, z0, rgb, fa);
            c.ribbon3D(x0, y0, z0, x1, y0, z1, rgb, ea, hw);
            c.ribbon3D(x0, yt, z0, x1, yt, z1, rgb, ea, hw);
            if (i % 2 == 0) c.ribbon3D(x0, y0, z0, x0, yt, z0, rgb, ea, hw * 0.85F);
            if (i % 2 == 0) c.ribbon3D(x0, yt, z0, cx, y0 + h, cz, rgb, ea, hw * 0.8F);
        }
    }

    /** 第一人称卷轴正面立体浮起：① 真实周边 3D 地形/冥海/浮岛 + 拱形星轨光束（COLOR_WRITE 通透无互吞）。 */
    public static void renderFirstPersonTerrain3D(
            PoseStack pose, MultiBufferSource buffers, float time, boolean glitch,
            double playerX, double playerY, double playerZ, float playerYawDeg,
            @Nullable BlockPos targetPos, boolean inAbyss
    ) {
        pose.pushPose();
        // 卷轴正面向玩家眼睛方向 (+Z) 立体浮起并上倾，绝不长到纸背！
        pose.translate(0.0F, -0.02F, 0.085F);
        pose.mulPose(Axis.XP.rotationDegrees(58.0F));
        // Minecraft yaw 0 faces +Z. On the scroll, forward is -Z and right is +X.
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + playerYawDeg));

        VertexConsumer vc = buffers.getBuffer(HoloTranslucentRenderType.create(TEX_HOLO_WHITE));
        Holo3DCtx c = new Holo3DCtx(vc, pose.last(), 0.0085F, time, glitch);

        int n = DreamAtlasTerrainSampler.GRID_SIZE, stride = 2, seaBase = 62;
        if (DreamAtlasTerrainSampler.hasValidGrid() && inAbyss) {
            float offX = (float) (DreamAtlasTerrainSampler.getCenterBlockX() - playerX);
            float offZ = (float) (DreamAtlasTerrainSampler.getCenterBlockZ() - playerZ);
            for (int gz = 0; gz < n - stride; gz += stride) {
                for (int gx = 0; gx < n - stride; gx += stride) {
                    int idx = gz * n + gx;
                    byte k = DreamAtlasTerrainSampler.cellKind[idx];
                    if (k == DreamAtlasTerrainSampler.KIND_EMPTY) continue;
                    float wx = (gx - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offX;
                    float wz = (gz - DreamAtlasTerrainSampler.HALF_GRID) * DreamAtlasTerrainSampler.STEP + offZ;
                    if (Math.hypot(wx + 2, wz + 2) > 41.0F) continue;
                    float wx2 = wx + stride * DreamAtlasTerrainSampler.STEP, wz2 = wz + stride * DreamAtlasTerrainSampler.STEP, s = 0.85F;
                    float h00 = (DreamAtlasTerrainSampler.topHeight[idx] - seaBase) * 0.55F;
                    float h10 = (DreamAtlasTerrainSampler.topHeight[gz * n + (gx + stride)] - seaBase) * 0.55F;
                    float h11 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + (gx + stride)] - seaBase) * 0.55F;
                    float h01 = (DreamAtlasTerrainSampler.topHeight[(gz + stride) * n + gx] - seaBase) * 0.55F;
                    if (k == DreamAtlasTerrainSampler.KIND_SEA) {
                        float wv = Mth.sin(time * 0.08F + wx * 0.14F + wz * 0.11F) * 0.4F;
                        c.ribbon3D(wx * s, wv, wz * s, wx2 * s, wv, wz * s, glitch ? 0x6E1220 : 0x2D88BE, 105, 0.0014F);
                    } else if (k == DreamAtlasTerrainSampler.KIND_FLOATING) {
                        float fy = Math.max(8.5F, h00 + 2.5F);
                        int fc = glitch ? 0xFF3248 : 0xC69BFF;
                        c.quad3D(wx * s, fy, wz * s, wx2 * s, fy, wz * s, wx2 * s, fy, wz2 * s, wx * s, fy, wz2 * s, fc, 85);
                        c.ribbon3D(wx * s, fy, wz * s, wx2 * s, fy, wz * s, fc, 200, 0.0018F);
                    } else {
                        int lc = glitch ? 0xAA2034 : 0x62E2E8;
                        c.quad3D(wx * s, h00, wz * s, wx2 * s, h10, wz * s, wx2 * s, h11, wz2 * s, wx * s, h01, wz2 * s, lc, 52);
                        c.ribbon3D(wx * s, h00, wz * s, wx2 * s, h10, wz * s, lc, 165, 0.0015F);
                    }
                }
            }
        }
        float pyOff = (float) Mth.clamp((playerY - seaBase) * 0.55, -1.0, 24.0);
        c.octa3D(0, pyOff + 2.0F, 0, 2.8F, glitch ? 0xFF5266 : 0xFFF2B2, 245);
        if (inAbyss && targetPos != null) {
            double dx = targetPos.getX() + 0.5 - playerX, dz = targetPos.getZ() + 0.5 - playerZ;
            double dist = Math.hypot(dx, dz);
            if (dist > 1.0) {
                float tx = (float) (dx / dist * Math.min(dist * 0.85, 37.0));
                float tz = (float) (dz / dist * Math.min(dist * 0.85, 37.0));
                float[] prev = null;
                for (int i = 0; i <= 14; i++) {
                    float t = i / 14.0F;
                    float[] pt = {tx * t, Mth.sin(t * Mth.PI) * 18.0F + pyOff + 2.0F, tz * t};
                    if (prev != null) c.glow3D(prev[0], prev[1], prev[2], pt[0], pt[1], pt[2], glitch ? 0xFF283E : 0xA8F6FF, 225, 0.0026F);
                    prev = pt;
                }
                c.octa3D(tx, pyOff + 2.0F, tz, 3.6F, glitch ? 0xFF3A4E : 0xE6F8FF, 245);
            }
        }
        pose.popPose();
    }

    /** 第一人称卷轴正面立体浮起：② V4「苍月双螺旋通天星塔」真 3D 全息（COLOR_WRITE 通透无互吞）。 */
    public static void renderFirstPersonSanctum3D(
            PoseStack pose, MultiBufferSource buffers, float time, boolean glitch,
            @Nullable double[] playerLocalPos, float playerYawDeg
    ) {
        pose.pushPose();
        pose.translate(0.0F, -0.02F, 0.095F);
        pose.mulPose(Axis.XP.rotationDegrees(58.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-playerYawDeg * 0.25F + time * 0.55F));

        VertexConsumer vc = buffers.getBuffer(HoloTranslucentRenderType.create(TEX_HOLO_WHITE));
        Holo3DCtx c = new Holo3DCtx(vc, pose.last(), 0.0049F, time, glitch);
        float cxS = 20.0F, cyS = 44.0F, czS = 20.0F;

        // 底座星盘环
        for (int i = 0; i < 32; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / 32.0) + time * 0.01F;
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / 32.0) + time * 0.01F;
            c.ribbon3D(Mth.cos(a0) * 52, -44, Mth.sin(a0) * 52, Mth.cos(a1) * 52, -44, Mth.sin(a1) * 52,
                    glitch ? 0xFF283C : 0x7CE8FF, 155, 0.0020F);
        }
        // 中央裂隙光井 + DNA 双螺旋主臂
        c.glow3D(0, -42, 0, 0, 40, 0, glitch ? 0xFF2A42 : 0x7CE8FF, 200, 0.0024F);
        float[] prevA = null, prevB = null;
        for (int i = 0; i <= 50; i++) {
            float t = i / 50.0F;
            float ang = (float) (Math.PI * 0.5 + t * Math.PI * 4.5);
            float rad = Mth.lerp(t, 13.8F, 9.2F), yy = Mth.lerp(t, -42.0F, 36.0F);
            float[] pA = {Mth.cos(ang) * rad, yy, Mth.sin(ang) * rad};
            float[] pB = {Mth.cos(ang + Mth.PI) * rad, yy, Mth.sin(ang + Mth.PI) * rad};
            if (prevA != null) {
                c.glow3D(prevA[0], prevA[1], prevA[2], pA[0], pA[1], pA[2], glitch ? 0xFF344C : 0x9EF4FF, 235, 0.0025F);
                c.glow3D(prevB[0], prevB[1], prevB[2], pB[0], pB[1], pB[2], glitch ? 0xCC1C32 : 0xC88CFF, 220, 0.0022F);
            }
            if (i % 7 == 0) c.ribbon3D(pA[0], pA[1], pA[2], pB[0], pB[1], pB[2], glitch ? 0x9E1426 : 0x62B8DC, 120, 0.0014F);
            prevA = pA; prevB = pB;
        }
        // 5 座圆形/八角悬挑殿翼 + 塔巅 8 派系星冠
        for (ModuleDef m : MODULES) {
            int rgb = glitch ? 0xFF2840 : m.colorRgb;
            float mx = m.cx - cxS, my = m.fy - cyS, mz = m.cz - czS;
            if (m.shape == 1 || m.shape == 3 || m.shape == 2) {
                drawCyl3D(c, mx, my, mz, m.radius, m.height, m.shape == 2 ? 8 : 10, rgb, 42, 200, 0.0016F);
            } else if (m.shape == 4) {
                drawCyl3D(c, mx, my, mz, m.radius, 3.0F, 10, rgb, 55, 220, 0.0018F);
                for (int f = 0; f < 8; f++) {
                    float a = (float) (f * Math.PI * 0.25 + Math.PI * 0.125);
                    float fx = mx + Mth.cos(a) * 11.8F, fz = mz + Mth.sin(a) * 11.8F;
                    c.glow3D(fx, my, fz, fx, my + 12.0F, fz, glitch ? 0xFF2E48 : FACTION_COLORS[f], 215, 0.0017F);
                }
            }
        }
        // 6 印柱与玩家位置
        for (int t = 0; t < 3; t++) {
            for (int i = 0; i < 2; i++) {
                boolean lit = DreamAtlasTerrainSampler.nodeLit[t][i];
                BlockPos np = DreamAtlasTerrainSampler.NODE_OFFSETS[t][i];
                int nc = glitch ? 0xFF3248 : (lit ? 0x9EFBFF : 0xF09EFF);
                c.glow3D(np.getX() - cxS, np.getY() - cyS, np.getZ() - czS,
                        np.getX() - cxS, np.getY() - cyS + (lit ? 13 : 9), np.getZ() - czS, nc, 240, 0.0020F);
                c.octa3D(np.getX() - cxS, np.getY() - cyS, np.getZ() - czS, lit ? 2.8F : 2.1F, nc, 245);
            }
        }
        if (playerLocalPos != null) {
            c.octa3D((float) playerLocalPos[0] - cxS, (float) playerLocalPos[1] - cyS + 2.0F, (float) playerLocalPos[2] - czS,
                    3.2F, glitch ? 0xFF6070 : 0xFFF7CA, 255);
        }
        pose.popPose();
    }
}
