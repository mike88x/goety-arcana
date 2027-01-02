package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import java.util.HashMap;
import java.util.Map;

/**
 * V5.1 《僭神之印》胸前 Curios 3D 神冕天体仪渲染器（纯原生 MC 1.20.1 / Forge）。
 * <ul>
 *   <li>5 层立体像素厚度绘制 32x256 八帧动画贴图；</li>
 *   <li>佩戴《万法织律长袍》时自动避让胸核移至左胸；</li>
 *   <li>内置连续角速度积分，时缓激活时平滑加速至 2.6x 并转为苍金神辉（零跳帧）；</li>
 *   <li>双层交错神环与 4 枚微缩浮游星棱共用同一张 128x128 HALO 图集，单次 getBuffer 合批。</li>
 * </ul>
 */
public class UsurperSealCurioRenderer implements ICurioRenderer {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_ascension_icons.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final float[] LAYER_Z_OFFSETS = {-0.024F, -0.012F, 0.0F, 0.012F, 0.024F};
    private static final int FULL_BRIGHT = 0xF000F0;

    // 连续角速度积分缓存：[lastAge, outerDeg, innerDeg]，避免速度切换时跳帧
    private static final Map<Integer, float[]> SPIN_STATE = new HashMap<>();

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack, SlotContext slotContext, PoseStack pose,
            RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light,
            float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {

        LivingEntity entity = slotContext.entity();
        pose.pushPose();
        ICurioRenderer.translateIfSneaking(pose, entity);
        if (parent.getModel() instanceof HumanoidModel<?> humanoid) {
            humanoid.body.translateAndRotate(pose);
        }

        CompoundTag tag = entity.getPersistentData();
        boolean wearingRobe = tag.getBoolean("goetyarcana.coronation_active")
                || tag.getBoolean("goetyarcana.robe_active")
                || tag.getInt("goetyarcana.robe_echo_mask") != 0;
        boolean hasChestArmor = !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        double zOffset = hasChestArmor ? -0.310D : (wearingRobe ? -0.270D : -0.205D);
        double xOffset = wearingRobe ? 0.18D : 0.0D;
        double yOffset = wearingRobe ? 0.40D : 0.24D;

        pose.translate(xOffset, yOffset, zOffset);
        pose.scale(0.30F, 0.30F, 0.30F);

        float sway = Mth.sin(ageInTicks * 0.09F) * 0.06F
                + Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.12F;
        pose.mulPose(Axis.ZP.rotationDegrees(sway * 10.0F));
        pose.mulPose(Axis.XP.rotationDegrees(3.0F + limbSwingAmount * 4.0F));

        // 采样无 .mcmeta 正方形图集 Row 1（usurper_seal），杜绝 8x 纵向切片
        int frame = ((int) (ageInTicks * 0.5F)) & 7;
        float u0 = frame / 8.0F;
        float u1 = (frame + 1) / 8.0F;
        float v0 = 1.0F / 8.0F;
        float v1 = 2.0F / 8.0F;

        drawLayeredSeal(pose, buffers, light, u0, u1, v0, v1);

        boolean timeSlowActive = tag.getLong("goetyarcana.time_slow_until") > entity.level().getGameTime();
        float[] spin = stepSpin(entity.getId(), ageInTicks, timeSlowActive ? 2.6F : 1.0F);
        drawSovereignRings(pose, buffers, spin[1], spin[2], ageInTicks, timeSlowActive);
        pose.popPose();
    }

    private static float[] stepSpin(int entityId, float ageInTicks, float speedMult) {
        if (SPIN_STATE.size() > 128) {
            SPIN_STATE.clear();
        }
        float[] st = SPIN_STATE.computeIfAbsent(entityId, k -> new float[]{ageInTicks, 0.0F, 0.0F});
        float dt = ageInTicks - st[0];
        if (dt < 0.0F || dt > 12.0F) {
            dt = 0.0F;
        }
        st[0] = ageInTicks;
        st[1] = (st[1] + dt * 1.45F * speedMult) % 360.0F;
        st[2] = (st[2] - dt * 2.25F * speedMult) % 360.0F;
        return st;
    }

    private static void drawLayeredSeal(PoseStack pose, MultiBufferSource buffers,
                                        int light, float u0, float u1, float v0, float v1) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int i = 0; i < LAYER_Z_OFFSETS.length; i++) {
            float z = LAYER_Z_OFFSETS[i];
            float shade = (i == 0 || i == LAYER_Z_OFFSETS.length - 1) ? 1.0F : 0.72F;
            if (i != LAYER_Z_OFFSETS.length - 1) {
                emitQuadUv(vc, m, n, z, 0.5F, u0, u1, v0, v1, -1.0F, light, shade, shade, shade, 1.0F);
            }
            if (i != 0) {
                emitQuadUv(vc, m, n, z, 0.5F, u0, u1, v0, v1, 1.0F, light, shade, shade, shade, 1.0F);
            }
        }
    }

    /** 贴背平行双层逆向旋转神冕星环 + 4 枚微缩浮游星棱（零穿胸甲，单次 getBuffer 合批）。 */
    private static void drawSovereignRings(PoseStack pose, MultiBufferSource buffers,
                                           float outerDeg, float innerDeg,
                                           float ageInTicks, boolean timeSlowActive) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO_TEX));
        float r = timeSlowActive ? 0.86F : 0.96F;
        float g = timeSlowActive ? 0.94F : 0.42F;
        float b = timeSlowActive ? 1.00F : 0.44F;
        float alpha = timeSlowActive ? 0.92F : 0.62F;
        float breatheTilt = Mth.sin(ageInTicks * 0.08F) * 5.0F;

        // 外神冕主环（平行贴背 z=+0.024F，采样 Tile (0,0)）
        pose.pushPose();
        pose.translate(0.0D, 0.0D, 0.024D);
        pose.mulPose(Axis.XP.rotationDegrees(breatheTilt));
        pose.mulPose(Axis.ZP.rotationDegrees(outerDeg));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.58F, 0.0F, 0.5F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, r, g, b, alpha);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.58F, 0.0F, 0.5F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, r, g, b, alpha);
        pose.popPose();

        // 内八芒星轨环（平行贴背 z=+0.042F，逆向旋转，采样 Tile (1,0)）
        pose.pushPose();
        pose.translate(0.0D, 0.0D, 0.042D);
        pose.mulPose(Axis.YP.rotationDegrees(-breatheTilt * 0.8F));
        pose.mulPose(Axis.ZP.rotationDegrees(innerDeg));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.46F, 0.5F, 1.0F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, 1.0F, 0.88F, 0.56F, alpha * 0.92F);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.46F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, 1.0F, 0.88F, 0.56F, alpha * 0.92F);
        pose.popPose();

        // 4 枚微缩悬浮星棱（采样 Tile (1,1)）
        pose.pushPose();
        pose.translate(0.0D, 0.0D, 0.056D + Mth.sin(ageInTicks * 0.14F) * 0.015D);
        pose.mulPose(Axis.ZP.rotationDegrees(outerDeg * 0.55F));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.64F, 0.5F, 1.0F, 0.5F, 1.0F, -1.0F, FULL_BRIGHT, 1.0F, 0.94F, 0.72F, timeSlowActive ? 0.95F : 0.66F);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.64F, 0.5F, 1.0F, 0.5F, 1.0F, 1.0F, FULL_BRIGHT, 1.0F, 0.94F, 0.72F, timeSlowActive ? 0.95F : 0.66F);
        pose.popPose();
    }

    private static void emitQuadUv(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                   float z, float h, float u0, float u1, float v0, float v1, float nz,
                                   int light, float r, float g, float b, float a) {
        if (nz < 0.0F) {
            vtx(vc, m, n, -h, -h, z, u0, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, h, -h, z, u1, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, h, h, z, u1, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, h, z, u0, v1, nz, light, r, g, b, a);
        } else {
            vtx(vc, m, n, h, -h, z, u0, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, -h, z, u1, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, h, z, u1, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, h, h, z, u0, v1, nz, light, r, g, b, a);
        }
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Matrix3f n,
                            float x, float y, float z, float u, float v, float nz,
                            int light, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, nz).endVertex();
    }
}
