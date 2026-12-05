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
 * 缠绕藤蔓（多藤交错囚笼 + 破土棘爪版）：
 * <ul>
 *   <li>1 根粗壮主棘藤逆时针螺旋勒紧，外加 2 根稍细副藤顺时针错落交织成荆棘囚笼；</li>
 *   <li>全部藤梢在末端平滑收尖，彻底告别平头直管截断感；</li>
 *   <li>脚底增加 6 根斜刺钻出的破土棘爪，死死扣住目标脚踝；</li>
 *   <li>保持单一 {@code entityCutoutNoCull} 批次绘制，纯原生零额外依赖。</li>
 * </ul>
 */
public class BrambleVinesRenderer extends EntityRenderer<BrambleVinesEntity> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/bramble_strand.png");

    private static final int MAIN_SEGMENTS = 48;
    private static final int SUB_SEGMENTS = 36;
    private static final int CLAW_COUNT = 6;
    private static final int CLAW_SEGMENTS = 5;

    private static final float MAIN_TURNS = 2.15F;
    private static final float UV_REPEAT = 3.5F;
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
        float clawProgress = Mth.clamp(progress * 1.45F, 0.0F, 1.0F);
        renderRootClaws(consumer, matrix, normal, clawProgress,
                radius, vineHeight, thickness * 0.46F, seedPhase, light);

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
        double[] previous = helixPoint(0.0D, radius, height, turns, spin);
        float prevTaper = widthTaper(0.0F, drawn, segments);
        for (int i = 0; i < drawn; i++) {
            double t = (i + 1) / (double) segments;
            double[] current = helixPoint(t, radius, height, turns, spin);
            float curTaper = widthTaper((float) t, drawn, segments);
            float segHalfW = baseHalfW * 0.5F * (prevTaper + curTaper);
            float v0 = (float) i / segments * UV_REPEAT + vOffset;
            float v1 = (float) (i + 1) / segments * UV_REPEAT + vOffset;
            ribbon(consumer, matrix, normal, previous, current, segHalfW, v0, v1, shade, light);
            previous = current;
            prevTaper = curTaper;
        }
    }

    /** 破土抓踝棘爪：从地面外围向上斜刺包拢目标脚踝，末端收尖。 */
    private static void renderRootClaws(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                                        float progress, float radius, float vineHeight,
                                        float baseHalfW, float seedPhase, int light) {
        int drawn = Math.round(progress * CLAW_SEGMENTS);
        if (drawn < 1) {
            return;
        }
        double clawH = Mth.clamp(vineHeight * 0.30F, 0.36F, 0.92F);
        for (int c = 0; c < CLAW_COUNT; c++) {
            double baseAng = seedPhase + c * (Mth.TWO_PI / CLAW_COUNT);
            double[] prev = clawPoint(0.0D, baseAng, radius, clawH, c);
            for (int s = 0; s < drawn; s++) {
                double t = (s + 1) / (double) CLAW_SEGMENTS;
                double[] cur = clawPoint(t, baseAng, radius, clawH, c);
                float taper = Mth.clamp(1.15F - (float) (s + 0.5F) / drawn * 0.92F, 0.14F, 1.15F);
                ribbon(consumer, matrix, normal, prev, cur, baseHalfW * taper,
                        s * 0.25F, (s + 1) * 0.25F, 0.85F, light);
                prev = cur;
            }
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
        double r = radius * (1.30D - 0.48D * t);
        double y = -0.08D + Math.pow(t, 0.82D) * clawH;
        return new double[]{Math.cos(curveAng) * r, y, Math.sin(curveAng) * r};
    }

    /** 根部微粗，当前生长前沿最后几段逐步收尖成刺梢。 */
    private static float widthTaper(float t, int drawn, int totalSegments) {
        float tipT = drawn / (float) totalSegments;
        float remain = Math.max(0.0F, tipT - t);
        float tipFactor = remain < 0.18F ? Mth.clamp(remain / 0.18F, 0.16F, 1.0F) : 1.0F;
        float rootFactor = t < 0.15F ? 1.14F - t * 0.9F : 1.0F;
        return tipFactor * rootFactor;
    }

    private static void ribbon(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                               double[] from, double[] to, float halfWidth,
                               float v0, float v1, float shade, int light) {
        double dx = to[0] - from[0];
        double dy = to[1] - from[1];
        double dz = to[2] - from[2];
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-5D) {
            return;
        }
        dx /= length;
        dy /= length;
        dz /= length;

        double sx = -dz;
        double sz = dx;
        double sl = Math.sqrt(sx * sx + sz * sz);
        if (sl < 1.0E-4D) {
            sx = 1.0D;
            sz = 0.0D;
            sl = 1.0D;
        }
        sx = sx / sl * halfWidth;
        sz = sz / sl * halfWidth;
        quad(consumer, matrix, normal, from, to, sx, 0.0D, sz, v0, v1, shade, light);

        double tx = dy * sz;
        double ty = dz * sx - dx * sz;
        double tz = -dy * sx;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl > 1.0E-4D) {
            tx = tx / tl * halfWidth;
            ty = ty / tl * halfWidth;
            tz = tz / tl * halfWidth;
            quad(consumer, matrix, normal, from, to, tx, ty, tz, v0, v1, shade, light);
        }
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                             double[] from, double[] to,
                             double ox, double oy, double oz,
                             float v0, float v1, float shade, int light) {
        int c = Math.max(0, Math.min(255, Math.round(shade * 255.0F)));
        consumer.vertex(matrix, (float) (from[0] - ox), (float) (from[1] - oy), (float) (from[2] - oz))
                .color(c, c, c, 255).uv(0.0F, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (to[0] - ox), (float) (to[1] - oy), (float) (to[2] - oz))
                .color(c, c, c, 255).uv(0.0F, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (to[0] + ox), (float) (to[1] + oy), (float) (to[2] + oz))
                .color(c, c, c, 255).uv(1.0F, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, (float) (from[0] + ox), (float) (from[1] + oy), (float) (from[2] + oz))
                .color(c, c, c, 255).uv(1.0F, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
    }
}
