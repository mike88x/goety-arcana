package com.goetyarcana.client.fx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 全模组客户端「地面法阵」公共贴地采样与合规 RenderType 工具类（纯原生 MC 1.20.1 / Forge 47.3.22，零 Mixin）：
 * <ul>
 *   <li>读取真实视觉/碰撞顶面高度，解决 1 层薄雪（0.125 格碰撞箱为空）、地毯、半砖、台阶与缓坡截断问题；</li>
 *   <li>限制单次相对高度偏移与墙体立面跳过，防止洞穴矮顶吸天花板与悬崖边拉丝；</li>
 *   <li>统一提供 {@code COLOR_WRITE + LEQUAL_DEPTH_TEST + NO_CULL + FULL_LIGHT} 合规管线（零 ADDITIVE_TRANSPARENCY / RenderType.eyes）。</li>
 * </ul>
 */
public final class GroundSigilRenderHelper {

    public static final double DEFAULT_LIFT = 0.055D;
    private static final int FULL_LIGHT = 0x00F000F0;

    private GroundSigilRenderHelper() {
    }

    /** 合规半透明自发光贴图 RenderType（实体自发光着色器，不写深度，不受夕阳/黑夜污染）。 */
    public static RenderType sigilTranslucent(ResourceLocation texture) {
        return SigilRenderTypes.translucent(texture);
    }

    /** 合规亮部辉光贴图 RenderType（使用 LIGHTNING_TRANSPARENCY，彻底替代 ADDITIVE_TRANSPARENCY / RenderType.eyes）。 */
    public static RenderType sigilLightning(ResourceLocation texture) {
        return SigilRenderTypes.lightning(texture);
    }

    /** 合规纯色发光线条/圆环 RenderType（POSITION_COLOR + LIGHTNING_TRANSPARENCY + COLOR_WRITE + LEQUAL_DEPTH_TEST）。 */
    public static final RenderType COLOR_LIGHTNING = SigilRenderTypes.COLOR_LIGHTNING;

    /**
     * 采样指定水平坐标处真正可贴合的视觉地表高度，并叠加 {@code yLift}。
     * <p>若未找到合理地表（悬空或实心墙体内部），回退返回 {@code refY + yLift}，确保绝不吸到天花板或悬崖撕裂。</p>
     */
    public static double sampleGroundY(@Nullable ClientLevel level, double worldX, double worldZ,
                                       double refY, double yLift) {
        if (level == null) {
            return refY + yLift;
        }
        int bx = Mth.floor(worldX);
        int bz = Mth.floor(worldZ);
        int baseY = Mth.floor(refY + 0.15D);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(bx, baseY, bz);

        double foundTop = Double.NaN;
        int foundBlockY = baseY;
        double baseTop = getSurfaceTopY(level, pos);

        if (!Double.isNaN(baseTop)) {
            if (baseTop <= baseY + 0.60D && isHeadroomOpen(level, bx, baseY + 1, bz)) {
                // 基准格本身即为薄层（1~4 层雪、地毯、下半砖）或顶面偏低，直接贴合
                foundTop = baseTop;
                foundBlockY = baseY;
            } else if (baseTop > baseY + 0.60D) {
                // 判断是站立格（上方开放）还是撞进实心墙/台阶侧面
                if (isHeadroomOpen(level, bx, baseY + 1, bz)) {
                    foundTop = baseTop;
                    foundBlockY = baseY;
                } else {
                    // 最多向上探 1 格（台阶/斜坡上一步）；超过 1 格说明是实心墙体/洞穴立柱，直接放弃抬升防吸顶
                    pos.set(bx, baseY + 1, bz);
                    double upTop = getSurfaceTopY(level, pos);
                    if (!Double.isNaN(upTop) && isHeadroomOpen(level, bx, baseY + 2, bz)) {
                        foundTop = upTop;
                        foundBlockY = baseY + 1;
                    } else {
                        return refY + yLift;
                    }
                }
            }
        }

        // 若基准格为空或植物，从 baseY 向下最多扫 2 格寻找落脚地
        if (Double.isNaN(foundTop)) {
            for (int dy = 0; dy >= -2; dy--) {
                pos.set(bx, baseY + dy, bz);
                double top = getSurfaceTopY(level, pos);
                if (!Double.isNaN(top)) {
                    foundTop = top;
                    foundBlockY = baseY + dy;
                    break;
                }
            }
        }

        if (Double.isNaN(foundTop)) {
            return refY + yLift;
        }
        // 若整格顶面正上方盖有 1~4 层薄雪或地毯（其碰撞箱为空），顺带抬至薄层表面避免截断
        if (foundTop >= foundBlockY + 0.90D) {
            pos.set(bx, foundBlockY + 1, bz);
            double coverTop = getSurfaceTopY(level, pos);
            if (!Double.isNaN(coverTop) && coverTop <= foundBlockY + 1.60D
                    && isHeadroomOpen(level, bx, foundBlockY + 2, bz)) {
                foundTop = coverTop;
            }
        }
        double clampedTop = Mth.clamp(foundTop, refY - 1.50D, refY + 1.85D);
        return clampedTop + yLift;
    }

    /** 检查目标格上方一格是否开放（允许法阵贴在该顶面而不吸进实心墙体内）。 */
    private static boolean isHeadroomOpen(ClientLevel level, int bx, int checkY, int bz) {
        BlockPos.MutableBlockPos abovePos = new BlockPos.MutableBlockPos(bx, checkY, bz);
        BlockState aboveState = level.getBlockState(abovePos);
        if (aboveState.isAir()) {
            return true;
        }
        if (!aboveState.getFluidState().isEmpty()) {
            return false;
        }
        VoxelShape col = aboveState.getCollisionShape(level, abovePos);
        if (!col.isEmpty() && col.max(Direction.Axis.Y) > 0.60D) {
            return false;
        }
        return true;
    }

    /** 提取方块的视觉/碰撞顶面世界 Y；不可作为地表的装饰（花、草、火把、高非满铺植物等）返回 NaN。 */
    private static double getSurfaceTopY(ClientLevel level, BlockPos.MutableBlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return Double.NaN;
        }
        if (!state.getFluidState().isEmpty()) {
            BlockPos.MutableBlockPos abovePos = new BlockPos.MutableBlockPos(pos.getX(), pos.getY() + 1, pos.getZ());
            BlockState above = level.getBlockState(abovePos);
            if (above.getFluidState().isEmpty() && above.getCollisionShape(level, abovePos).isEmpty()) {
                return pos.getY() + state.getFluidState().getHeight(level, pos);
            }
            return Double.NaN;
        }
        VoxelShape col = state.getCollisionShape(level, pos);
        if (!col.isEmpty()) {
            return pos.getY() + col.max(Direction.Axis.Y);
        }
        // 1 层薄雪碰撞箱为空，必须改读视觉 Shape
        VoxelShape vis = state.getShape(level, pos);
        if (vis.isEmpty()) {
            return Double.NaN;
        }
        if (state.getBlock() instanceof SnowLayerBlock
                || state.is(BlockTags.WOOL_CARPETS)
                || state.is(Blocks.MOSS_CARPET)) {
            return pos.getY() + vis.max(Direction.Axis.Y);
        }
        if (vis.min(Direction.Axis.X) <= 0.05D && vis.max(Direction.Axis.X) >= 0.95D
                && vis.min(Direction.Axis.Z) <= 0.05D && vis.max(Direction.Axis.Z) >= 0.95D
                && vis.max(Direction.Axis.Y) <= 0.55D) {
            return pos.getY() + vis.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    /**
     * 极坐标细分贴地贴图圆盘（传入未经过相机偏移平移的原始 {@code poseStack} 与 {@code camPos}）。
     * UV 严格锁定在 {@code [0,1]} 单位圆内旋转，零重复鬼影。
     */
    public static void emitTerrainFittedDisc(@Nullable ClientLevel level, PoseStack poseStack, Vec3 camPos,
                                             VertexConsumer vc, double worldX, double refY, double worldZ,
                                             float radius, float rotRad, double yLift,
                                             float r, float g, float b, float alpha) {
        int ai = toByte(alpha);
        if (ai <= 1 || radius <= 0.04F) {
            return;
        }
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);

        int radialSteps = radius <= 2.4F ? 3 : (radius <= 5.5F ? 4 : 5);
        int angularSegs = radius <= 2.4F ? 16 : (radius <= 5.5F ? 20 : 24);

        float[] cosA = new float[angularSegs + 1];
        float[] sinA = new float[angularSegs + 1];
        float[] uDir = new float[angularSegs + 1];
        float[] vDir = new float[angularSegs + 1];
        for (int si = 0; si <= angularSegs; si++) {
            float theta = si * Mth.TWO_PI / angularSegs;
            cosA[si] = Mth.cos(theta);
            sinA[si] = Mth.sin(theta);
            float texAng = theta - rotRad;
            uDir[si] = Mth.cos(texAng);
            vDir[si] = Mth.sin(texAng);
        }

        double centerY = sampleGroundY(level, worldX, worldZ, refY, yLift);
        double[][] ringY = new double[radialSteps][angularSegs];
        for (int step = 0; step < radialSteps; step++) {
            float rad = radius * ((step + 1) / (float) radialSteps);
            for (int si = 0; si < angularSegs; si++) {
                double wx = worldX + cosA[si] * rad;
                double wz = worldZ + sinA[si] * rad;
                ringY[step][si] = sampleGroundY(level, wx, wz, refY, yLift);
            }
        }

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        float cx = (float) (worldX - camPos.x);
        float cy = (float) (centerY - camPos.y);
        float cz = (float) (worldZ - camPos.z);

        for (int step = 0; step < radialSteps; step++) {
            float fOut = (step + 1) / (float) radialSteps;
            float radOut = radius * fOut;
            float fIn = step / (float) radialSteps;
            float radIn = radius * fIn;

            for (int si = 0; si < angularSegs; si++) {
                int sn = (si + 1) % angularSegs;

                float xo0 = (float) (worldX + cosA[si] * radOut - camPos.x);
                float yo0 = (float) (ringY[step][si] - camPos.y);
                float zo0 = (float) (worldZ + sinA[si] * radOut - camPos.z);
                float uo0 = 0.5F + 0.5F * fOut * uDir[si];
                float vo0 = 0.5F + 0.5F * fOut * vDir[si];

                float xo1 = (float) (worldX + cosA[sn] * radOut - camPos.x);
                float yo1 = (float) (ringY[step][sn] - camPos.y);
                float zo1 = (float) (worldZ + sinA[sn] * radOut - camPos.z);
                float uo1 = 0.5F + 0.5F * fOut * uDir[sn];
                float vo1 = 0.5F + 0.5F * fOut * vDir[sn];

                if (step == 0) {
                    emitEntityQuad(vc, mat, norm,
                            cx, cy, cz, 0.5F, 0.5F,
                            cx, cy, cz, 0.5F, 0.5F,
                            xo1, yo1, zo1, uo1, vo1,
                            xo0, yo0, zo0, uo0, vo0,
                            ri, gi, bi, ai);
                } else {
                    float xi0 = (float) (worldX + cosA[si] * radIn - camPos.x);
                    float yi0 = (float) (ringY[step - 1][si] - camPos.y);
                    float zi0 = (float) (worldZ + sinA[si] * radIn - camPos.z);
                    float ui0 = 0.5F + 0.5F * fIn * uDir[si];
                    float vi0 = 0.5F + 0.5F * fIn * vDir[si];

                    float xi1 = (float) (worldX + cosA[sn] * radIn - camPos.x);
                    float yi1 = (float) (ringY[step - 1][sn] - camPos.y);
                    float zi1 = (float) (worldZ + sinA[sn] * radIn - camPos.z);
                    float ui1 = 0.5F + 0.5F * fIn * uDir[sn];
                    float vi1 = 0.5F + 0.5F * fIn * vDir[sn];

                    emitEntityQuad(vc, mat, norm,
                            xi0, yi0, zi0, ui0, vi0,
                            xi1, yi1, zi1, ui1, vi1,
                            xo1, yo1, zo1, uo1, vo1,
                            xo0, yo0, zo0, uo0, vo0,
                            ri, gi, bi, ai);
                }
            }
        }
        poseStack.popPose();
    }

    /**
     * 贴地 {@code NEW_ENTITY} 渐变圆环（适配 {@code WHITE_TEX} 的 {@code FrostEliteFX}/{@code FrostPhase2FX}，正反双面）。
     */
    public static void emitTerrainFittedTexturedRing(@Nullable ClientLevel level, PoseStack poseStack, Vec3 camPos,
                                                     VertexConsumer vc, double worldX, double refY, double worldZ,
                                                     float radius, float width, int segs, double yLift,
                                                     float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (a <= 2 || radius <= 0.05F) {
            return;
        }
        int safeSegs = Math.max(8, segs);
        // Densify angular sampling so a strip never spans more than ~0.35 block of arc;
        // otherwise a 36-seg ring at radius 13 crosses a snow step in 2+ block-long diagonals.
        safeSegs = Math.max(safeSegs, Mth.ceil((float) (Math.PI * 2.0D * (radius + width * 0.5F)) / 0.35F));
        safeSegs = Math.min(safeSegs, 192);
        float rIn = Math.max(0.05F, radius - width * 0.5F);
        float rOut = radius + width * 0.5F;
        // Split the band radially (<=0.15 block) so every vertex samples its own ground height;
        // avoids the ring cutting through the vertical faces of snow layers / 1-block steps.
        int bands = Math.max(2, Mth.ceil(Math.max(0.05F, width) / 0.15F));
        bands = Math.min(bands, 16);

        float[] cosA = new float[safeSegs];
        float[] sinA = new float[safeSegs];
        double[][] yGrid = new double[bands + 1][safeSegs];
        for (int i = 0; i < safeSegs; i++) {
            float ang = i * Mth.TWO_PI / safeSegs;
            cosA[i] = Mth.cos(ang);
            sinA[i] = Mth.sin(ang);
        }
        for (int sIdx = 0; sIdx <= bands; sIdx++) {
            float rad = Mth.lerp(sIdx / (float) bands, rIn, rOut);
            for (int i = 0; i < safeSegs; i++) {
                yGrid[sIdx][i] = sampleGroundY(level, worldX + cosA[i] * rad,
                        worldZ + sinA[i] * rad, refY, yLift);
            }
        }

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        for (int sIdx = 0; sIdx < bands; sIdx++) {
            float rad0 = Mth.lerp(sIdx / (float) bands, rIn, rOut);
            float rad1 = Mth.lerp((sIdx + 1) / (float) bands, rIn, rOut);
            int a0 = Math.round(a * (1.0F - sIdx / (float) bands));
            int a1 = Math.round(a * (1.0F - (sIdx + 1) / (float) bands));
            float v0 = sIdx / (float) bands;
            float v1 = (sIdx + 1) / (float) bands;
            for (int i = 0; i < safeSegs; i++) {
                int n = (i + 1) % safeSegs;
                float xi0 = (float) (worldX + cosA[i] * rad0 - camPos.x);
                float yi0 = (float) (yGrid[sIdx][i] - camPos.y);
                float zi0 = (float) (worldZ + sinA[i] * rad0 - camPos.z);
                float xi1 = (float) (worldX + cosA[n] * rad0 - camPos.x);
                float yi1 = (float) (yGrid[sIdx][n] - camPos.y);
                float zi1 = (float) (worldZ + sinA[n] * rad0 - camPos.z);
                float xo0 = (float) (worldX + cosA[i] * rad1 - camPos.x);
                float yo0 = (float) (yGrid[sIdx + 1][i] - camPos.y);
                float zo0 = (float) (worldZ + sinA[i] * rad1 - camPos.z);
                float xo1 = (float) (worldX + cosA[n] * rad1 - camPos.x);
                float yo1 = (float) (yGrid[sIdx + 1][n] - camPos.y);
                float zo1 = (float) (worldZ + sinA[n] * rad1 - camPos.z);
                double hMin = Math.min(Math.min(yGrid[sIdx][i], yGrid[sIdx][n]),
                        Math.min(yGrid[sIdx + 1][i], yGrid[sIdx + 1][n]));
                double hMax = Math.max(Math.max(yGrid[sIdx][i], yGrid[sIdx][n]),
                        Math.max(yGrid[sIdx + 1][i], yGrid[sIdx + 1][n]));
                if (hMax - hMin <= 0.26D && hMax - hMin > 1.0E-5D) {
                    // Thin snow/carpet steps: keep the whole cell on the higher surface instead of
                    // letting the diagonal dip into the block's vertical face.
                    yi0 = (float) (hMax - camPos.y);
                    yi1 = yi0;
                    yo0 = yi0;
                    yo1 = yi0;
                }

                vc.vertex(mat, xi0, yi0, zi0).color(r, g, b, a0).uv(0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                vc.vertex(mat, xi1, yi1, zi1).color(r, g, b, a0).uv(1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                vc.vertex(mat, xo1, yo1, zo1).color(r, g, b, a1).uv(1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                vc.vertex(mat, xo0, yo0, zo0).color(r, g, b, a1).uv(0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();

                vc.vertex(mat, xi1, yi1, zi1).color(r, g, b, a0).uv(1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                vc.vertex(mat, xi0, yi0, zi0).color(r, g, b, a0).uv(0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                vc.vertex(mat, xo0, yo0, zo0).color(r, g, b, a1).uv(0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                vc.vertex(mat, xo1, yo1, zo1).color(r, g, b, a1).uv(1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
            }
        }
        poseStack.popPose();
    }

    /**
     * 贴地 {@code NEW_ENTITY} 六芒星（边长分段采样地表，适应起伏地形与雪片，正反双面）。
     */
    public static void emitTerrainFittedTexturedHexagram(@Nullable ClientLevel level, PoseStack poseStack, Vec3 camPos,
                                                         VertexConsumer vc, double worldX, double refY, double worldZ,
                                                         float radius, float halfWidth, float rotRad, double yLift,
                                                         float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 235.0F);
        if (a <= 2 || radius <= 0.1F) {
            return;
        }
        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        for (int tri = 0; tri < 2; tri++) {
            float offset = rotRad + tri * (Mth.PI / 3.0F);
            for (int e = 0; e < 3; e++) {
                float a0 = offset + e * Mth.TWO_PI / 3.0F;
                float a1 = offset + ((e + 1) % 3) * Mth.TWO_PI / 3.0F;
                double sx = worldX + Mth.cos(a0) * radius;
                double sz = worldZ + Mth.sin(a0) * radius;
                double ex = worldX + Mth.cos(a1) * radius;
                double ez = worldZ + Mth.sin(a1) * radius;
                double dx = ex - sx;
                double dz = ez - sz;
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len < 1.0E-4D) {
                    continue;
                }
                float nx = (float) (-dz / len * halfWidth);
                float nz = (float) (dx / len * halfWidth);
                // Subdivide each edge to <=0.30 block and sample the ground at ALL four corners of
                // every strip piece; long 3-block segments used to cut through snow-layer faces.
                int subSegs = (int) Math.max(4, Math.min(96, Math.ceil(len / 0.30D)));

                for (int s = 0; s < subSegs; s++) {
                    double f0 = s / (double) subSegs;
                    double f1 = (s + 1) / (double) subSegs;
                    double wx0 = Mth.lerp(f0, sx, ex);
                    double wz0 = Mth.lerp(f0, sz, ez);
                    double wx1 = Mth.lerp(f1, sx, ex);
                    double wz1 = Mth.lerp(f1, sz, ez);

                    float y0a = (float) (sampleGroundY(level, wx0 - nx, wz0 - nz, refY, yLift) - camPos.y);
                    float y0b = (float) (sampleGroundY(level, wx0 + nx, wz0 + nz, refY, yLift) - camPos.y);
                    float y1a = (float) (sampleGroundY(level, wx1 - nx, wz1 - nz, refY, yLift) - camPos.y);
                    float y1b = (float) (sampleGroundY(level, wx1 + nx, wz1 + nz, refY, yLift) - camPos.y);

                    float px0 = (float) (wx0 - camPos.x);
                    float pz0 = (float) (wz0 - camPos.z);
                    float px1 = (float) (wx1 - camPos.x);
                    float pz1 = (float) (wz1 - camPos.z);
                    float hMin = Math.min(Math.min(y0a, y0b), Math.min(y1a, y1b));
                    float hMax = Math.max(Math.max(y0a, y0b), Math.max(y1a, y1b));
                    if (hMax - hMin <= 0.26F && hMax - hMin > 1.0E-5F) {
                        y0a = hMax;
                        y0b = hMax;
                        y1a = hMax;
                        y1b = hMax;
                    }

                    vc.vertex(mat, px0 - nx, y0a, pz0 - nz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                    vc.vertex(mat, px0 + nx, y0b, pz0 + nz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                    vc.vertex(mat, px1 + nx, y1b, pz1 + nz).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();
                    vc.vertex(mat, px1 - nx, y1a, pz1 - nz).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, 1, 0).endVertex();

                    vc.vertex(mat, px0 + nx, y0b, pz0 + nz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                    vc.vertex(mat, px0 - nx, y0a, pz0 - nz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                    vc.vertex(mat, px1 - nx, y1a, pz1 - nz).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                    vc.vertex(mat, px1 + nx, y1b, pz1 + nz).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0, -1, 0).endVertex();
                }
            }
        }
        poseStack.popPose();
    }

    /**
     * 贴地 {@code POSITION_COLOR} 纯色进度圆环（适配 {@code VoidSoulReworkFX}/{@code ShriekPhase4FX}/{@code ShriekPhase2BFX}）。
     */
    public static void emitTerrainFittedColorRing(@Nullable ClientLevel level, PoseStack poseStack, Vec3 camPos,
                                                  VertexConsumer vc, double worldX, double refY, double worldZ,
                                                  float rInner, float rOuter, int totalSegs, float frac,
                                                  float rotRad, double yLift,
                                                  float r, float g, float b, float alpha) {
        if (alpha <= 0.005F || rOuter <= 0.02F) {
            return;
        }
        int safeTotal = Math.max(6, totalSegs);
        int drawSegs = Math.max(1, Math.round(safeTotal * Mth.clamp(frac, 0.0F, 1.0F)));
        float safeIn = Math.max(0.02F, Math.min(rInner, rOuter - 0.01F));
        int pointCount = (drawSegs == safeTotal) ? safeTotal : (drawSegs + 1);
        int bands = Math.max(2, Mth.ceil(Math.max(0.05F, rOuter - safeIn) / 0.15F));
        bands = Math.min(bands, 16);

        // Angular density based on the actual total angle (respect progress fill).
        int maxAngles = Math.min(192, Mth.ceil((float) (Math.PI * 2.0D * rOuter) / 0.35F));
        if (drawSegs == safeTotal && maxAngles > safeTotal) {
            int newTotal = maxAngles;
            safeTotal = newTotal;
            drawSegs = newTotal;
            pointCount = newTotal;
        }

        float[] cosA = new float[pointCount];
        float[] sinA = new float[pointCount];
        double[][] yGrid = new double[bands + 1][pointCount];
        for (int i = 0; i < pointCount; i++) {
            float ang = rotRad + i * Mth.TWO_PI / safeTotal;
            cosA[i] = Mth.cos(ang);
            sinA[i] = Mth.sin(ang);
        }
        for (int sIdx = 0; sIdx <= bands; sIdx++) {
            float rad = Mth.lerp(sIdx / (float) bands, safeIn, rOuter);
            for (int i = 0; i < pointCount; i++) {
                yGrid[sIdx][i] = sampleGroundY(level, worldX + cosA[i] * rad,
                        worldZ + sinA[i] * rad, refY, yLift);
            }
        }

        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(alpha);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        for (int sIdx = 0; sIdx < bands; sIdx++) {
            float rad0 = Mth.lerp(sIdx / (float) bands, safeIn, rOuter);
            float rad1 = Mth.lerp((sIdx + 1) / (float) bands, safeIn, rOuter);
            for (int i = 0; i < drawSegs; i++) {
                int n = (drawSegs == safeTotal) ? ((i + 1) % safeTotal) : (i + 1);
                float xi0 = (float) (worldX + cosA[i] * rad0 - camPos.x);
                float yi0 = (float) (yGrid[sIdx][i] - camPos.y);
                float zi0 = (float) (worldZ + sinA[i] * rad0 - camPos.z);

                float xo0 = (float) (worldX + cosA[i] * rad1 - camPos.x);
                float yo0 = (float) (yGrid[sIdx + 1][i] - camPos.y);
                float zo0 = (float) (worldZ + sinA[i] * rad1 - camPos.z);

                float xo1 = (float) (worldX + cosA[n] * rad1 - camPos.x);
                float yo1 = (float) (yGrid[sIdx + 1][n] - camPos.y);
                float zo1 = (float) (worldZ + sinA[n] * rad1 - camPos.z);

                float xi1 = (float) (worldX + cosA[n] * rad0 - camPos.x);
                float yi1 = (float) (yGrid[sIdx][n] - camPos.y);
                float zi1 = (float) (worldZ + sinA[n] * rad0 - camPos.z);
                double hMin = Math.min(Math.min(yGrid[sIdx][i], yGrid[sIdx][n]),
                        Math.min(yGrid[sIdx + 1][i], yGrid[sIdx + 1][n]));
                double hMax = Math.max(Math.max(yGrid[sIdx][i], yGrid[sIdx][n]),
                        Math.max(yGrid[sIdx + 1][i], yGrid[sIdx + 1][n]));
                if (hMax - hMin <= 0.26D && hMax - hMin > 1.0E-5D) {
                    yi0 = (float) (hMax - camPos.y);
                    yi1 = yi0;
                    yo0 = yi0;
                    yo1 = yi0;
                }

                vc.vertex(mat, xi0, yi0, zi0).color(ir, ig, ib, ia).endVertex();
                vc.vertex(mat, xo0, yo0, zo0).color(ir, ig, ib, ia).endVertex();
                vc.vertex(mat, xo1, yo1, zo1).color(ir, ig, ib, ia).endVertex();
                vc.vertex(mat, xi1, yi1, zi1).color(ir, ig, ib, ia).endVertex();
            }
        }
        poseStack.popPose();
    }

    /**
     * 贴地 {@code POSITION_COLOR} 斜坡立体冲击环（外圈贴合地表，内圈顺坡抬高 {@code height}）。
     */
    public static void emitTerrainFittedSlopedRing(@Nullable ClientLevel level, PoseStack poseStack, Vec3 camPos,
                                                   VertexConsumer vc, double worldX, double refY, double worldZ,
                                                   float rInner, float rOuter, float height, int segs, double yLift,
                                                   float r, float g, float b, float alpha) {
        if (alpha <= 0.005F || rOuter <= 0.04F) {
            return;
        }
        int safeSegs = Math.max(8, segs);
        float safeIn = Math.max(0.05F, Math.min(rInner, rOuter - 0.02F));

        float[] cosA = new float[safeSegs];
        float[] sinA = new float[safeSegs];
        double[] yIn = new double[safeSegs];
        double[] yOut = new double[safeSegs];
        for (int i = 0; i < safeSegs; i++) {
            float ang = i * Mth.TWO_PI / safeSegs;
            cosA[i] = Mth.cos(ang);
            sinA[i] = Mth.sin(ang);
            yIn[i] = sampleGroundY(level, worldX + cosA[i] * safeIn, worldZ + sinA[i] * safeIn, refY, yLift) + height;
            yOut[i] = sampleGroundY(level, worldX + cosA[i] * rOuter, worldZ + sinA[i] * rOuter, refY, yLift);
        }

        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(alpha);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < safeSegs; i++) {
            int n = (i + 1) % safeSegs;
            float xi0 = (float) (worldX + cosA[i] * safeIn - camPos.x);
            float yi0 = (float) (yIn[i] - camPos.y);
            float zi0 = (float) (worldZ + sinA[i] * safeIn - camPos.z);

            float xo0 = (float) (worldX + cosA[i] * rOuter - camPos.x);
            float yo0 = (float) (yOut[i] - camPos.y);
            float zo0 = (float) (worldZ + sinA[i] * rOuter - camPos.z);

            float xo1 = (float) (worldX + cosA[n] * rOuter - camPos.x);
            float yo1 = (float) (yOut[n] - camPos.y);
            float zo1 = (float) (worldZ + sinA[n] * rOuter - camPos.z);

            float xi1 = (float) (worldX + cosA[n] * safeIn - camPos.x);
            float yi1 = (float) (yIn[n] - camPos.y);
            float zi1 = (float) (worldZ + sinA[n] * safeIn - camPos.z);

            vc.vertex(mat, xi0, yi0, zi0).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, xo0, yo0, zo0).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, xo1, yo1, zo1).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, xi1, yi1, zi1).color(ir, ig, ib, ia).endVertex();
        }
        poseStack.popPose();
    }

    private static void emitEntityQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                       float x0, float y0, float z0, float u0, float v0,
                                       float x1, float y1, float z1, float u1, float v1,
                                       float x2, float y2, float z2, float u2, float v2,
                                       float x3, float y3, float z3, float u3, float v3,
                                       int r, int g, int b, int a) {
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).uv(u2, v2)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).uv(u3, v3)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    private static final class SigilRenderTypes extends RenderType {

        private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> LIGHTNING_CACHE = new ConcurrentHashMap<>();

        private static final RenderType COLOR_LIGHTNING = create(
                "goetyarcana_ground_sigil_color_lightning",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)
        );

        private SigilRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode,
                                 int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                 Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType translucent(ResourceLocation texture) {
            return TRANSLUCENT_CACHE.computeIfAbsent(texture, tex -> create(
                    "goetyarcana_ground_sigil_trans_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    CompositeState.builder()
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

        private static RenderType lightning(ResourceLocation texture) {
            return LIGHTNING_CACHE.computeIfAbsent(texture, tex -> create(
                    "goetyarcana_ground_sigil_light_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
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
