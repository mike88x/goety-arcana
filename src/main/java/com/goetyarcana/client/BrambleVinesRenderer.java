package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.BrambleVinesEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 缠绕藤蔓（连续焊接丝带 + 破土棘爪 + 藤毒骷髅版）：
 * <ul>
 *   <li>1 根粗壮主棘藤逆时针螺旋勒紧，外加 2 根稍细副藤顺时针错落交织成荆棘囚笼；</li>
 *   <li>采用节点切线帧连续焊接丝带（Ribbon Strip），相邻段共点、自适应弧长 UV，消除转弯锯齿与拉伸；</li>
 *   <li>脚底增加 6 根收紧抓踝的破土棘爪，末端平滑收尖成刺梢；</li>
 *   <li>若服务端同步了藤毒标记（{@code entity.hasPoison()}），在目标头顶渲染悬浮呼吸的毒骷髅，兼容免疫效果 BOSS；</li>
 *   <li>纯原生 MC 1.20.1 渲染管线，零第三方依赖。</li>
 * </ul>
 */
public class BrambleVinesRenderer extends EntityRenderer<BrambleVinesEntity> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/bramble_strand.png");
    private static final ResourceLocation POISON_SKULL_TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/poison_skull.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAIN_SEGMENTS = 48;
    private static final int SUB_SEGMENTS = 36;
    private static final int CLAW_COUNT = 6;
    private static final int CLAW_SEGMENTS = 7;

    private static final float MAIN_TURNS = 2.15F;
    private static final int GROW_TICKS = 16;
    private static final int TIGHTEN_TICKS = 20;

    public BrambleVinesRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(BrambleVinesEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(BrambleVinesEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        float age = entity.tickCount + partialTick;
        float life = entity.getLife() + partialTick;
        float grow = Mth.clamp(age / GROW_TICKS, 0.0F, 1.0F);
        float tighten = Mth.clamp((age - GROW_TICKS) / TIGHTEN_TICKS, 0.0F, 1.0F);

        float deathStart = entity.getEntangleTicks() - BrambleVinesEntity.DEATH_TICKS;
        float death = Mth.clamp((life - deathStart) / (float) BrambleVinesEntity.DEATH_TICKS, 0.0F, 1.0F);
        if (death >= 1.0F) {
            return;
        }

        // 按目标体型缩放，半径比身体半宽稍宽避免穿模
        float width = Math.max(0.25F, entity.getTargetWidth());
        float height = Math.max(0.5F, entity.getTargetHeight());
        float radius = Mth.clamp(Math.max(width * 0.5F + 0.24F, height * 0.17F + 0.22F), 0.45F, 1.9F);
        float vineHeight = Mth.clamp(height * 0.92F, 0.8F, 4.6F);
        float thickness = Mth.clamp(radius * 0.45F, 0.16F, 0.52F);

        float squeeze = 1.0F - 0.20F * tighten;
        radius *= squeeze;
        vineHeight *= 1.0F - 0.04F * tighten;
        if (tighten >= 1.0F && death <= 0.0F) {
            radius += Mth.sin(age * 0.35F) * 0.014F;
        }
        radius *= 1.0F - 0.45F * death;
        thickness *= 1.0F - 0.50F * death;
        vineHeight *= 1.0F - 0.15F * death;

        float seedPhase = (entity.getId() * 1.37F) % Mth.TWO_PI;
        float spin = age * 0.05F + seedPhase;
        float progress = grow * (1.0F - death);

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        PoseStack.Pose entry = pose.last();
        Matrix4f matrix = entry.pose();
        Matrix3f normal = entry.normal();

        // 1) 主粗藤（逆时针盘旋勒紧）
        renderHelixVine(consumer, matrix, normal, progress, MAIN_SEGMENTS,
                radius, vineHeight, thickness, MAIN_TURNS, spin, 0.0F, 1.0F, light);

        // 2) 两条顺时针反向副棘藤，交错咬合成荆棘囚笼
        float subProgress = Mth.clamp(progress * 1.15F - 0.08F, 0.0F, 1.0F);
        renderHelixVine(consumer, matrix, normal, subProgress, SUB_SEGMENTS,
                radius * 1.05F, vineHeight * 0.94F, thickness * 0.56F,
                -1.65F, -spin * 0.72F + 1.05F, 0.4F, 0.88F, light);
        renderHelixVine(consumer, matrix, normal, subProgress, SUB_SEGMENTS,
                radius * 0.98F, vineHeight * 0.82F, thickness * 0.48F,
                -1.45F, -spin * 0.65F + 3.95F, 0.8F, 0.85F, light);

        // 3) 脚底 6 根破土抓踝棘爪
        float clawProgress = Mth.clamp(progress * 1.20F, 0.0F, 1.0F);
        renderRootClaws(consumer, matrix, normal, clawProgress,
                radius, vineHeight, thickness * 0.46F, seedPhase, light);

        // 4) 若附带藤毒，在目标头顶渲染悬浮呼吸的毒骷髅标记（需同步 DATA_POISON）
        if (entity.hasPoison()) {
            renderPoisonSkull(pose, buffers, age, height, death);
        }

        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    private static void renderHelixVine(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                        float progress, int segments, float radius, float height,
                                        float baseHalfW, float turns, float spin,
                                        float vOffset, float shade, int light) {
        int drawn = Math.round(progress * segments);
        if (drawn < 1) {
            return;
        }
        double[][] points = new double[drawn + 1][];
        float[] halfWidths = new float[drawn + 1];
        for (int k = 0; k <= drawn; k++) {
            double t = k / (double) segments;
            points[k] = helixPoint(t, radius, height, turns, spin);
            halfWidths[k] = baseHalfW * widthTaper((float) t, drawn, segments);
        }
        float uvScale = 1.0F / Math.max(0.28F, baseHalfW * 4.2F);
        renderWeldedRibbon(consumer, matrix, normal, points, halfWidths, uvScale, vOffset, shade, light);
    }

    /** 破土抓踝棘爪：从地面贴踝外缘向上斜刺包拢目标脚踝，末端平滑收尖。 */
    private static void renderRootClaws(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                        float progress, float radius, float vineHeight,
                                        float baseHalfW, float seedPhase, int light) {
        int drawn = Math.round(progress * CLAW_SEGMENTS);
        if (drawn < 1) {
            return;
        }
        double clawH = Mth.clamp(vineHeight * 0.30F, 0.36F, 0.92F);
        float uvScale = 1.0F / Math.max(0.28F, baseHalfW * 4.2F);
        for (int c = 0; c < CLAW_COUNT; c++) {
            double baseAng = seedPhase + c * (Mth.TWO_PI / CLAW_COUNT);
            double[][] points = new double[drawn + 1][];
            float[] halfWidths = new float[drawn + 1];
            for (int s = 0; s <= drawn; s++) {
                double t = s / (double) CLAW_SEGMENTS;
                points[s] = clawPoint(t, baseAng, radius, clawH, c);
                float u = s / (float) drawn;
                float taper = Mth.clamp(1.05F - u * 0.95F, 0.10F, 1.05F);
                halfWidths[s] = baseHalfW * taper;
            }
            renderWeldedRibbon(consumer, matrix, normal, points, halfWidths, uvScale, c * 0.35F, 0.85F, light);
        }
    }

    private static double[] helixPoint(double t, float radius, float height, float turns, float spin) {
        double angle = t * (Math.PI * 2.0D) * turns - Math.PI / 2.0D + spin;
        double r = radius * (1.0D - 0.24D * t);
        double wobble = Math.sin(spin * 2.2D + t * 4.8D) * 0.045D;
        double x = Math.cos(angle) * r + wobble;
        double z = Math.sin(angle) * r;
        double y = -0.15D + t * (height + 0.15D);
        return new double[]{x, y, z};
    }

    private static double[] clawPoint(double t, double baseAng, float radius, double clawH, int idx) {
        double curveAng = baseAng + (idx % 2 == 0 ? 0.28D : -0.28D) * t;
        double r = radius * (1.14D - 0.36D * t);
        double y = -0.08D + Math.pow(t, 0.82D) * clawH;
        return new double[]{Math.cos(curveAng) * r, y, Math.sin(curveAng) * r};
    }

    /** 根部微粗，当前生长前沿最后几段逐步收尖成刺梢。 */
    private static float widthTaper(float t, int drawn, int totalSegments) {
        float tipT = drawn / (float) totalSegments;
        float remain = Math.max(0.0F, tipT - t);
        float tipFactor = remain < 0.18F ? Mth.clamp(remain / 0.18F, 0.12F, 1.0F) : 1.0F;
        float rootFactor = t < 0.15F ? 1.14F - t * 0.9F : 1.0F;
        return tipFactor * rootFactor;
    }

    /**
     * 顶点连续焊接丝带：用中心差分计算每个节点的平滑切线帧与正交侧向向量，
     * 按真实弧长推进 UV，相邻段共用同一组截面对角顶点，消除转弯断节与翘边毛刺。
     */
    private static void renderWeldedRibbon(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                           double[][] points, float[] halfWidths,
                                           float uvScale, float vOffset, float shade, int light) {
        int n = points.length;
        if (n < 2) {
            return;
        }
        double[][] tangents = new double[n][3];
        double[][] sideVecs = new double[n][3];
        double[][] upVecs = new double[n][3];
        float[] vCoords = new float[n];
        vCoords[0] = vOffset;

        for (int k = 0; k < n; k++) {
            if (k > 0) {
                double dx = points[k][0] - points[k - 1][0];
                double dy = points[k][1] - points[k - 1][1];
                double dz = points[k][2] - points[k - 1][2];
                vCoords[k] = vCoords[k - 1] + (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) * uvScale);
            }

            int prevIdx = Math.max(0, k - 1);
            int nextIdx = Math.min(n - 1, k + 1);
            double tx = points[nextIdx][0] - points[prevIdx][0];
            double ty = points[nextIdx][1] - points[prevIdx][1];
            double tz = points[nextIdx][2] - points[prevIdx][2];
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1.0E-5D) {
                if (k > 0) {
                    tx = tangents[k - 1][0];
                    ty = tangents[k - 1][1];
                    tz = tangents[k - 1][2];
                } else {
                    tx = 0.0D;
                    ty = 1.0D;
                    tz = 0.0D;
                }
            } else {
                tx /= tl;
                ty /= tl;
                tz /= tl;
            }
            tangents[k][0] = tx;
            tangents[k][1] = ty;
            tangents[k][2] = tz;

            double sx = -tz;
            double sy = 0.0D;
            double sz = tx;
            double sl = Math.sqrt(sx * sx + sz * sz);
            if (sl < 1.0E-4D) {
                if (k > 0) {
                    sx = sideVecs[k - 1][0];
                    sy = sideVecs[k - 1][1];
                    sz = sideVecs[k - 1][2];
                } else {
                    sx = 1.0D;
                    sy = 0.0D;
                    sz = 0.0D;
                }
            } else {
                sx /= sl;
                sz /= sl;
                if (k > 0 && (sx * sideVecs[k - 1][0] + sy * sideVecs[k - 1][1] + sz * sideVecs[k - 1][2]) < 0.0D) {
                    sx = -sx;
                    sz = -sz;
                }
            }
            sideVecs[k][0] = sx;
            sideVecs[k][1] = sy;
            sideVecs[k][2] = sz;

            double ux = ty * sz - tz * sy;
            double uy = tz * sx - tx * sz;
            double uz = tx * sy - ty * sx;
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (ul < 1.0E-4D) {
                if (k > 0) {
                    ux = upVecs[k - 1][0];
                    uy = upVecs[k - 1][1];
                    uz = upVecs[k - 1][2];
                } else {
                    ux = 0.0D;
                    uy = 1.0D;
                    uz = 0.0D;
                }
            } else {
                ux /= ul;
                uy /= ul;
                uz /= ul;
            }
            upVecs[k][0] = ux;
            upVecs[k][1] = uy;
            upVecs[k][2] = uz;
        }

        for (int i = 0; i < n - 1; i++) {
            float w0 = halfWidths[i];
            float w1 = halfWidths[i + 1];
            float v0 = vCoords[i];
            float v1 = vCoords[i + 1];

            // 交叉双面片：水平侧向平面 S 与正交法向平面 U
            emitWeldedSegment(consumer, matrix, normal, points[i], points[i + 1],
                    sideVecs[i][0] * w0, sideVecs[i][1] * w0, sideVecs[i][2] * w0,
                    sideVecs[i + 1][0] * w1, sideVecs[i + 1][1] * w1, sideVecs[i + 1][2] * w1,
                    v0, v1, shade, light);
            emitWeldedSegment(consumer, matrix, normal, points[i], points[i + 1],
                    upVecs[i][0] * w0, upVecs[i][1] * w0, upVecs[i][2] * w0,
                    upVecs[i + 1][0] * w1, upVecs[i + 1][1] * w1, upVecs[i + 1][2] * w1,
                    v0, v1, shade, light);
        }
    }

    private static void emitWeldedSegment(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                          double[] from, double[] to,
                                          double ox0, double oy0, double oz0,
                                          double ox1, double oy1, double oz1,
                                          float v0, float v1, float shade, int light) {
        int c = Math.max(0, Math.min(255, Math.round(shade * 255.0F)));
        consumer.vertex(matrix, (float) (from[0] - ox0), (float) (from[1] - oy0), (float) (from[2] - oz0))
                .color(c, c, c, 255).uv(0.0F, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (to[0] - ox1), (float) (to[1] - oy1), (float) (to[2] - oz1))
                .color(c, c, c, 255).uv(0.0F, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (to[0] + ox1), (float) (to[1] + oy1), (float) (to[2] + oz1))
                .color(c, c, c, 255).uv(1.0F, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (from[0] + ox0), (float) (from[1] + oy0), (float) (from[2] + oz0))
                .color(c, c, c, 255).uv(1.0F, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
    }

    /** 在被藤毒侵蚀的目标头顶渲染面向镜头的绿色毒骷髅标记。 */
    private void renderPoisonSkull(PoseStack pose, MultiBufferSource buffers,
                                   float age, float targetHeight, float death) {
        int alpha = Math.max(0, Math.min(255, Math.round(235.0F * (1.0F - death))));
        if (alpha <= 0) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0D, targetHeight + 0.48D + Mth.sin(age * 0.16F) * 0.06F, 0.0D);
        pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
        float skullScale = 0.56F * Mth.clamp(age / 8.0F, 0.25F, 1.0F) * (1.0F - 0.35F * death);
        pose.scale(skullScale, skullScale, skullScale);

        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(POISON_SKULL_TEXTURE));
        skullVertex(consumer, matrix, normal, -0.5F, -0.5F, 0.0F, 1.0F, alpha);
        skullVertex(consumer, matrix, normal, 0.5F, -0.5F, 1.0F, 1.0F, alpha);
        skullVertex(consumer, matrix, normal, 0.5F, 0.5F, 1.0F, 0.0F, alpha);
        skullVertex(consumer, matrix, normal, -0.5F, 0.5F, 0.0F, 0.0F, alpha);
        pose.popPose();
    }

    private static void skullVertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                   float x, float y, float u, float v, int alpha) {
        consumer.vertex(matrix, x, y, 0.0F)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_LIGHT)
                .normal(normal, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }
}
