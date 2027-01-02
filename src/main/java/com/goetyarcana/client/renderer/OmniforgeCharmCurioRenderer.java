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

/**
 * 《织骸共鸣印》胸前 Curios 微缩多层旋转天体仪渲染器。
 * <ul>
 *   <li>平时锁定暗紫 / 古金 / 星白，施法共鸣时点亮当前派系微光；</li>
 *   <li>佩戴《万法织律长袍》时自动移至左胸，避免与长袍中央星核重叠；</li>
 *   <li>外围附加两道 3D 倾斜交错旋转的微缩天体仪星环（使用纯原生 entityTranslucentEmissive）。</li>
 * </ul>
 */
public class OmniforgeCharmCurioRenderer implements ICurioRenderer {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_ascension_icons.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final float[] LAYER_Z_OFFSETS = {-0.022F, -0.011F, 0.0F, 0.011F, 0.022F};
    private static final int FULL_BRIGHT = 0xF000F0;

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
        double zOffset = hasChestArmor ? -0.305D : (wearingRobe ? -0.265D : -0.200D);
        double xOffset = wearingRobe ? 0.18D : 0.0D;
        double yOffset = wearingRobe ? 0.40D : 0.24D;

        pose.translate(xOffset, yOffset, zOffset);
        pose.scale(0.28F, 0.28F, 0.28F);

        float sway = Mth.sin(ageInTicks * 0.10F) * 0.07F
                + Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.15F;
        pose.mulPose(Axis.ZP.rotationDegrees(sway * 10.0F));
        pose.mulPose(Axis.XP.rotationDegrees(3.0F + limbSwingAmount * 4.0F));

        // 采样无 .mcmeta 正方形图集 Row 0（omniforge_resonance_charm），杜绝 8x 纵向切片
        int frame = ((int) (ageInTicks * 0.5F)) & 7;
        float u0 = frame / 8.0F;
        float u1 = (frame + 1) / 8.0F;
        float v0 = 0.0F;
        float v1 = 1.0F / 8.0F;

        drawLayeredCharm(pose, buffers, light, u0, u1, v0, v1);
        drawArmillaryRings(pose, buffers, entity, ageInTicks);
        pose.popPose();
    }

    private static void drawLayeredCharm(PoseStack pose, MultiBufferSource buffers, int light,
                                         float u0, float u1, float v0, float v1) {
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

    /** 贴背平行双层反向旋转紧凑微环（零穿胸甲，施法共鸣时点亮派系色）。 */
    private static void drawArmillaryRings(PoseStack pose, MultiBufferSource buffers,
                                           LivingEntity entity, float ageInTicks) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO_TEX));
        CompoundTag tag = entity.getPersistentData();
        boolean active = tag.getLong("goetyarcana.last_spell_until") > entity.level().getGameTime();
        float r = 0.94F, g = 0.84F, b = 0.54F;
        if (active) {
            int idx = tag.getInt("goetyarcana.last_spell_type");
            if (idx >= 0 && idx < OmniforgeLootVisualsFX.SCHOOL_RGB.length) {
                float[] rgb = OmniforgeLootVisualsFX.SCHOOL_RGB[idx];
                r = Mth.lerp(0.65F, 1.0F, rgb[0]);
                g = Mth.lerp(0.65F, 1.0F, rgb[1]);
                b = Mth.lerp(0.65F, 1.0F, rgb[2]);
            }
        }
        float alpha = active ? 0.88F : 0.48F;
        float breatheTilt = Mth.sin(ageInTicks * 0.08F) * 4.5F;

        // 贴背外环（z=+0.024F，采样 Tile (1,0)）
        pose.pushPose();
        pose.translate(0.0D, 0.0D, 0.024D);
        pose.mulPose(Axis.XP.rotationDegrees(breatheTilt));
        pose.mulPose(Axis.ZP.rotationDegrees(ageInTicks * 2.0F));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.56F, 0.5F, 1.0F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, r, g, b, alpha);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.56F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, r, g, b, alpha);
        pose.popPose();

        // 贴背内细环（z=+0.040F，逆向旋转）
        pose.pushPose();
        pose.translate(0.0D, 0.0D, 0.040D);
        pose.mulPose(Axis.YP.rotationDegrees(-breatheTilt * 0.8F));
        pose.mulPose(Axis.ZP.rotationDegrees(-ageInTicks * 2.8F));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.44F, 0.5F, 1.0F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, 0.94F, 0.96F, 1.0F, alpha * 0.9F);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.44F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, 0.94F, 0.96F, 1.0F, alpha * 0.9F);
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
