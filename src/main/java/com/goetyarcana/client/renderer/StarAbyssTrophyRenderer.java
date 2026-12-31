package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * V5.3 《星渊见证》可放置 3D 奖杯方块实体渲染器（零硬依赖后端 BlockEntity 类）。
 * <ul>
 *   <li>通过 {@link BlockEntity#getUpdateTag()} 读取 {@code TrophyMode}（0 普通苍月 / 1 增效绯红 / 2 失控深绯裂律）；</li>
 *   <li>在祭坛底座上方悬浮单批合批渲染双层逆转立体星环 + 自转八面碎星核；</li>
 *   <li>提供 {@link #triggerTrophyChime(BlockPos)} 响应右键轻触敲钟，触发 40t 丝滑加速旋转脉动。</li>
 * </ul>
 */
public class StarAbyssTrophyRenderer implements BlockEntityRenderer<BlockEntity> {

    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/coronation_robe_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 轻触敲钟加速表：[posLong -> endGameTime]
    private static final Map<Long, Long> CHIME_UNTIL = new HashMap<>();

    public StarAbyssTrophyRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    /** 供客户端收到轻触包或本地右键时调用：驱动奖杯星环短暂加速旋转 40 tick。 */
    public static void triggerTrophyChime(BlockPos pos) {
        if (pos == null) return;
        if (CHIME_UNTIL.size() > 64) {
            CHIME_UNTIL.clear();
        }
        long now = net.minecraft.client.Minecraft.getInstance().level != null
                ? net.minecraft.client.Minecraft.getInstance().level.getGameTime() : 0L;
        CHIME_UNTIL.put(pos.asLong(), now + 40L);
    }

    @Override
    public void render(BlockEntity be, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        long now = be.getLevel().getGameTime();
        float time = now + partialTick;

        int mode = 0;
        CompoundTag tag = be.getUpdateTag();
        if (tag != null && tag.contains("TrophyMode")) {
            mode = Mth.clamp(tag.getInt("TrophyMode"), 0, 2);
        }

        float chimeBoost = 0.0F;
        Long end = CHIME_UNTIL.get(be.getBlockPos().asLong());
        if (end != null) {
            float rem = (end - now) - partialTick;
            if (rem <= 0.0F) {
                CHIME_UNTIL.remove(be.getBlockPos().asLong());
            } else {
                float p = Mth.clamp(rem / 40.0F, 0.0F, 1.0F);
                chimeBoost = p * p;
            }
        }

        // 三模式专属主色板
        float or = mode == 0 ? 0.94F : (mode == 1 ? 0.98F : 1.00F);
        float og = mode == 0 ? 0.82F : (mode == 1 ? 0.72F : 0.42F);
        float ob = mode == 0 ? 0.52F : (mode == 1 ? 0.42F : 0.36F);
        float ir = mode == 0 ? 0.74F : (mode == 1 ? 0.98F : 1.00F);
        float ig = mode == 0 ? 0.88F : (mode == 1 ? 0.30F : 0.18F);
        float ib = mode == 0 ? 1.00F : (mode == 1 ? 0.44F : 0.34F);

        float bob = Mth.sin(time * 0.075F) * 0.035F + chimeBoost * 0.055F;
        float speedMult = 1.0F + chimeBoost * 4.5F;
        float outerYaw = time * 1.1F * speedMult;
        float innerRoll = -time * 1.65F * speedMult;
        float scale = 1.0F + chimeBoost * 0.14F;

        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO_TEX));
        pose.pushPose();
        pose.translate(0.5D, 0.78D + bob, 0.5D);
        pose.scale(scale, scale, scale);

        // 外星环（Tile (0,0)）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(outerYaw));
        pose.mulPose(Axis.XP.rotationDegrees(mode == 2 ? 28.0F : 18.0F));
        Matrix4f m1 = pose.last().pose();
        Matrix3f n1 = pose.last().normal();
        emitQuad(vc, m1, n1, -0.34F, -0.34F, 0.0F, 0.34F, 0.34F, 0.0F, 0.0F, 0.5F, 0.5F, 1.0F, or, og, ob, 0.92F);
        emitQuad(vc, m1, n1, -0.34F, -0.34F, 0.0F, 0.34F, 0.34F, 0.0F, 0.0F, 0.5F, 0.5F, -1.0F, or, og, ob, 0.92F);
        pose.popPose();

        // 内逆转星轮（Tile (1,0)）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-outerYaw * 1.4F));
        pose.mulPose(Axis.ZP.rotationDegrees(innerRoll));
        Matrix4f m2 = pose.last().pose();
        Matrix3f n2 = pose.last().normal();
        emitQuad(vc, m2, n2, -0.23F, -0.23F, 0.0F, 0.23F, 0.23F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, ir, ig, ib, 0.95F);
        emitQuad(vc, m2, n2, -0.23F, -0.23F, 0.0F, 0.23F, 0.23F, 0.5F, 0.0F, 1.0F, 0.5F, -1.0F, ir, ig, ib, 0.95F);
        pose.popPose();

        // 中央自转立体碎星核（十字双面星心 Tile (0,1)）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(time * 2.4F * speedMult));
        Matrix4f m3 = pose.last().pose();
        Matrix3f n3 = pose.last().normal();
        float cr = Mth.lerp(0.55F, 1.0F, ir);
        float cg = Mth.lerp(0.55F, 1.0F, ig);
        float cb = Mth.lerp(0.55F, 1.0F, ib);
        emitQuad(vc, m3, n3, -0.11F, -0.11F, 0.0F, 0.11F, 0.11F, 0.0F, 0.5F, 0.5F, 1.0F, 1.0F, cr, cg, cb, 0.98F);
        emitQuad(vc, m3, n3, -0.11F, -0.11F, 0.0F, 0.11F, 0.11F, 0.0F, 0.5F, 0.5F, 1.0F, -1.0F, cr, cg, cb, 0.98F);
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        Matrix4f m4 = pose.last().pose();
        Matrix3f n4 = pose.last().normal();
        emitQuad(vc, m4, n4, -0.11F, -0.11F, 0.0F, 0.11F, 0.11F, 0.0F, 0.5F, 0.5F, 1.0F, 1.0F, cr, cg, cb, 0.98F);
        emitQuad(vc, m4, n4, -0.11F, -0.11F, 0.0F, 0.11F, 0.11F, 0.0F, 0.5F, 0.5F, 1.0F, -1.0F, cr, cg, cb, 0.98F);
        pose.popPose();

        pose.popPose();
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                 float x0, float y0, float z, float x1, float y1,
                                 float u0, float v0, float u1, float v1, float nz,
                                 float r, float g, float b, float a) {
        if (nz < 0.0F) {
            vtx(vc, m, n, x0, y1, z, u0, v1, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x1, y1, z, u1, v1, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x1, y0, z, u1, v0, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x0, y0, z, u0, v0, 0, 0, nz, r, g, b, a);
        } else {
            vtx(vc, m, n, x1, y1, z, u0, v1, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x0, y1, z, u1, v1, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x0, y0, z, u1, v0, 0, 0, nz, r, g, b, a);
            vtx(vc, m, n, x1, y0, z, u0, v0, 0, 0, nz, r, g, b, a);
        }
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Matrix3f n,
                            float x, float y, float z, float u, float v,
                            float nx, float ny, float nz,
                            float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(n, nx, ny, nz).endVertex();
    }
}
