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
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/omniforge_resonance_charm.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final float[] LAYER_Z_OFFSETS = {-0.028F, -0.014F, 0.0F, 0.014F, 0.028F};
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
        double zOffset = hasChestArmor ? -0.258D : (wearingRobe ? -0.228D : -0.172D);
        double xOffset = wearingRobe ? 0.19D : 0.0D;

        pose.translate(xOffset, 0.14D, zOffset);
        pose.scale(0.32F, 0.32F, 0.32F);

        float sway = Mth.sin(ageInTicks * 0.10F) * 0.07F
                + Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.15F;
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F + sway * 14.0F));
        pose.mulPose(Axis.XP.rotationDegrees(6.0F + limbSwingAmount * 7.0F));

        int frame = ((int) (ageInTicks * 0.5F)) & 7;
        float v0 = frame / 8.0F;
        float v1 = (frame + 1) / 8.0F;

        drawLayeredCharm(pose, buffers, light, v0, v1);
        drawArmillaryRings(pose, buffers, entity, ageInTicks);
        pose.popPose();
    }

    private static void drawLayeredCharm(PoseStack pose, MultiBufferSource buffers, int light, float v0, float v1) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int i = 0; i < LAYER_Z_OFFSETS.length; i++) {
            float z = LAYER_Z_OFFSETS[i];
            float shade = (i == 0 || i == LAYER_Z_OFFSETS.length - 1) ? 1.0F : 0.72F;
            if (i != LAYER_Z_OFFSETS.length - 1) {
                emitQuad(vc, m, n, z, v0, v1, -1.0F, light, shade, shade, shade, 1.0F);
            }
            if (i != 0) {
                emitQuad(vc, m, n, z, v0, v1, 1.0F, light, shade, shade, shade, 1.0F);
            }
        }
    }

    /** 微缩立体双层交错旋转天体仪星环 + 奇点自发光（施法共鸣时点亮派系色）。 */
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
        float alpha = active ? 0.88F : 0.46F;

        // 倾斜黄道星环（精确采样 128x128 HALO_TEX Tile (1,0): u=0.5..1.0, v=0.0..0.5）
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(58.0F));
        pose.mulPose(Axis.YP.rotationDegrees(ageInTicks * 2.2F));
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.5F, 1.0F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, r, g, b, alpha);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, r, g, b, alpha);
        pose.popPose();

        // 反向赤道细环
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-ageInTicks * 3.1F));
        pose.mulPose(Axis.ZP.rotationDegrees(32.0F));
        pose.scale(0.76F, 0.76F, 0.76F);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.5F, 1.0F, 0.0F, 0.5F, -1.0F, FULL_BRIGHT, 0.94F, 0.96F, 1.0F, alpha * 0.9F);
        emitQuadUv(vc, pose.last().pose(), pose.last().normal(), 0.0F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, FULL_BRIGHT, 0.94F, 0.96F, 1.0F, alpha * 0.9F);
        pose.popPose();
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                 float z, float v0, float v1, float nz,
                                 int light, float r, float g, float b, float a) {
        emitQuadUv(vc, m, n, z, 0.0F, 1.0F, v0, v1, nz, light, r, g, b, a);
    }

    private static void emitQuadUv(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                   float z, float u0, float u1, float v0, float v1, float nz,
                                   int light, float r, float g, float b, float a) {
        float h = 0.5F;
        if (nz < 0.0F) {
            vtx(vc, m, n, -h, -h, z, u0, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, h, -h, z, u1, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, h, h, z, u1, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, h, z, u0, v0, nz, light, r, g, b, a);
        } else {
            vtx(vc, m, n, h, -h, z, u0, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, -h, z, u1, v1, nz, light, r, g, b, a);
            vtx(vc, m, n, -h, h, z, u1, v0, nz, light, r, g, b, a);
            vtx(vc, m, n, h, h, z, u0, v0, nz, light, r, g, b, a);
        }
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Matrix3f n,
                            float x, float y, float z, float u, float v, float nz,
                            int light, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, nz).endVertex();
    }
}
