package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 硫火暴雨聚晶火焰弹（常态 & 不洁使徒强化弹）纯原生 3D 投射物视觉渲染助手：
 * <ul>
 *   <li>不绑定特定实体类名，在自己的投射物 {@code Renderer#render(...)} 中一行调用即可；</li>
 *   <li>渲染 3 片正交 3D 立体火焰弹核心 + 基于速度向量正交基严格对准飞行正后方的羽化火流星双层尾焰；</li>
 *   <li>全部使用 {@code COLOR_WRITE}，10–20 发齐飞交错重叠时不互相挖空深度，零矩形硬边。</li>
 * </ul>
 */
public final class InfernalFireballVisualHelper {

    private static final ResourceLocation SHOT_NORMAL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/infernal_fireball.png");
    private static final ResourceLocation SHOT_UNHOLY_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/unholy_infernal_fireball.png");
    private static final ResourceLocation TRAIL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/infernal_fireball_trail.png");

    private static final int FULL_LIGHT = 0xF000F0;

    private InfernalFireballVisualHelper() {
    }

    /**
     * 在当前投射物本地坐标系原点渲染立体火焰弹与火流星曳光尾焰。
     *
     * @param velocity   弹体速度向量（通过向量叉积正交基让尾焰严格锁定飞行正后方）
     * @param ageInTicks 实体存活 tick + partialTicks（用于自转脉动）
     * @param unholy     是否穿戴不洁长袍/不洁帽触发的使徒强化态
     */
    public static void render(PoseStack pose, MultiBufferSource buffers,
                              Vec3 velocity, float ageInTicks, boolean unholy) {
        ResourceLocation shotTex = unholy ? SHOT_UNHOLY_TEX : SHOT_NORMAL_TEX;
        float scale = unholy ? 0.48F : 0.40F;
        float spin = ageInTicks * 14.0F;

        // 1) 三片正交 3D 炽焰弹核心（任意视角看过去都有饱满球形与裂纹碎壳）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.mulPose(Axis.XP.rotationDegrees(spin * 0.55F));
        VertexConsumer shotVc = buffers.getBuffer(ShotRenderType.translucent(shotTex));
        emitCenteredCross(pose, shotVc, scale, 1.0F, 1.0F, 1.0F, 0.98F);
        pose.popPose();

        // 2) 直接用速度向量构造右手正交基（彻底避免欧拉角轴偏），尾焰紧贴飞行正后方
        double speedSq = velocity.lengthSqr();
        Vec3 dir = speedSq > 1.0E-6D ? velocity.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 refUp = Math.abs(dir.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(refUp).normalize();
        Vec3 up = right.cross(dir).normalize();

        float trailLen = unholy ? 1.08F : 0.88F;
        float trailHalfW = unholy ? 0.26F : 0.22F;
        float outerR = unholy ? 0.92F : 1.00F;
        float outerG = unholy ? 0.14F : 0.48F;
        float outerB = unholy ? 0.22F : 0.14F;

        float coreR = 1.00F;
        float coreG = unholy ? 0.72F : 0.92F;
        float coreB = unholy ? 0.68F : 0.65F;

        pose.pushPose();
        VertexConsumer trailVc = buffers.getBuffer(ShotRenderType.additive(TRAIL_TEX));

        // 外层大羽化火焰拖尾（right 与 up 正交十字片）
        emitBasisRibbon(pose, trailVc, dir, right, scale * 0.25F, -trailLen, trailHalfW,
                outerR, outerG, outerB, 0.88F);
        emitBasisRibbon(pose, trailVc, dir, up, scale * 0.25F, -trailLen, trailHalfW,
                outerR, outerG, outerB, 0.88F);

        // 内层高热炽白芯拖尾（更窄更短，突出中心能量流）
        emitBasisRibbon(pose, trailVc, dir, right, scale * 0.22F, -trailLen * 0.65F, trailHalfW * 0.52F,
                coreR, coreG, coreB, 0.95F);
        emitBasisRibbon(pose, trailVc, dir, up, scale * 0.22F, -trailLen * 0.65F, trailHalfW * 0.52F,
                coreR, coreG, coreB, 0.95F);
        pose.popPose();
    }

    private static void emitBasisRibbon(PoseStack pose, VertexConsumer vc,
                                        Vec3 dir, Vec3 sideAxis,
                                        float headOffset, float tailOffset, float halfW,
                                        float r, float g, float b, float alpha) {
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        float hx = (float) (dir.x * headOffset);
        float hy = (float) (dir.y * headOffset);
        float hz = (float) (dir.z * headOffset);

        float tx = (float) (dir.x * tailOffset);
        float ty = (float) (dir.y * tailOffset);
        float tz = (float) (dir.z * tailOffset);

        float sx = (float) (sideAxis.x * halfW);
        float sy = (float) (sideAxis.y * halfW);
        float sz = (float) (sideAxis.z * halfW);

        // v=1 对应弹头前端，v=0 对应羽化尾尖
        emitDoubleQuad(pose, vc,
                hx - sx, hy - sy, hz - sz,
                hx + sx, hy + sy, hz + sz,
                tx + sx, ty + sy, tz + sz,
                tx - sx, ty - sy, tz - sz,
                cr, cg, cb, ca);
    }

    private static void emitCenteredCross(PoseStack pose, VertexConsumer vc, float hs,
                                          float r, float g, float b, float alpha) {
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        emitDoubleQuad(pose, vc,
                -hs, -hs, 0.0F, hs, -hs, 0.0F, hs, hs, 0.0F, -hs, hs, 0.0F,
                cr, cg, cb, ca);
        emitDoubleQuad(pose, vc,
                0.0F, -hs, -hs, 0.0F, -hs, hs, 0.0F, hs, hs, 0.0F, hs, -hs,
                cr, cg, cb, ca);
        emitDoubleQuad(pose, vc,
                -hs, 0.0F, -hs, hs, 0.0F, -hs, hs, 0.0F, hs, -hs, 0.0F, hs,
                cr, cg, cb, ca);
    }

    private static void emitDoubleQuad(PoseStack pose, VertexConsumer vc,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       int cr, int cg, int cb, int ca) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        vertex(vc, m, n, x0, y0, z0, 0.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y1, z1, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x2, y2, z2, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x3, y3, z3, 0.0F, 0.0F, cr, cg, cb, ca);

        vertex(vc, m, n, x3, y3, z3, 0.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x2, y2, z2, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y1, z1, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, x0, y0, z0, 0.0F, 1.0F, cr, cg, cb, ca);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n,
                               float x, float y, float z, float u, float v,
                               int r, int g, int b, int a) {
        vc.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_LIGHT)
                .normal(n, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static final class ShotRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> ADD_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> TRANS_CACHE = new ConcurrentHashMap<>();

        private ShotRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                               int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                               Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType additive(ResourceLocation texture) {
            return ADD_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_fireball_add_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType translucent(ResourceLocation texture) {
            return TRANS_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_fireball_trans_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }
}
