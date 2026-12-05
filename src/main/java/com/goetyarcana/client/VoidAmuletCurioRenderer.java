package com.goetyarcana.client;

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
 * 虚空护身符胸口 Curios 挂件（立体加厚版 + 暗夜紫晶独立自发光 + 胸甲防穿模）：
 * <ul>
 *     <li>底图沿用 {@code textures/item/void_amulet.png}，沿局部 Z 轴挤出 5 层实体厚度；</li>
 *     <li>通过 {@code RenderType.eyes(EMISSIVE_TEXTURE)} 只让中央虚空泪滴星晶在暗处呼吸自发光；</li>
 *     <li>根据胸甲槽位是否穿戴动态调整前后 Z 偏移，兼容虚空套/灵魂套 3D 胸甲且空身时不悬空。</li>
 * </ul>
 */
public class VoidAmuletCurioRenderer implements ICurioRenderer {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/void_amulet.png");

    private static final ResourceLocation EMISSIVE_TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_amulet_emissive.png");

    /** 立体叠片 Z 偏移（共 5 层，赋予挂件沉稳实体厚度而不失精致）。 */
    private static final float[] LAYER_Z_OFFSETS = {-0.032F, -0.016F, 0.0F, 0.016F, 0.032F};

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

        // 动态护甲防穿模：穿胸甲时外移避开 3D 胸甲前片，空身时贴近外层皮肤不悬空
        boolean hasChestArmor = !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        double zOffset = hasChestArmor ? -0.248D : -0.168D;

        pose.translate(0.0D, 0.15D, zOffset);
        pose.scale(0.36F, 0.36F, 0.36F);

        // 柔和钟摆晃动 + 奔跑前倾惯性
        float sway = Mth.sin(ageInTicks * 0.11F) * 0.08F
                + Mth.cos(limbSwing * 0.6662F) * limbSwingAmount * 0.18F;
        float forwardSwing = limbSwingAmount * 8.0F;

        // 纹理 V 轴朝下：绕 Z 转 180° 使顶部红绳在上、骨牙朝下
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F + sway * 16.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-6.0F));
        pose.mulPose(Axis.XP.rotationDegrees(7.0F + forwardSwing));

        drawLayeredAmulet(pose, buffers, light);
        drawEmissiveCrystal(pose, buffers, ageInTicks);

        pose.popPose();
    }

    /** 绘制 5 层实体厚度的护身符本体（保持自然环境光，不随紫晶乱闪）。 */
    private static void drawLayeredAmulet(PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        for (int i = 0; i < LAYER_Z_OFFSETS.length; i++) {
            float z = LAYER_Z_OFFSETS[i];
            boolean isFrontSurface = (i == 0);
            boolean isBackSurface = (i == LAYER_Z_OFFSETS.length - 1);
            // 中间夹层略压暗以在侧视角呈现金属与骨牙的实体阴影厚度
            float shade = (isFrontSurface || isBackSurface) ? 1.0F : 0.72F;

            if (!isBackSurface) {
                emitFrontQuad(consumer, m, n, z, light, shade, shade, shade, 1.0F);
            }
            if (!isFrontSurface) {
                emitBackQuad(consumer, m, n, z, light, shade, shade, shade, 1.0F);
            }
        }
    }

    /** 使用 RenderType.eyes 加法层，在暗夜中仅点亮中央虚空泪滴晶石并带呼吸律动。 */
    private static void drawEmissiveCrystal(PoseStack pose, MultiBufferSource buffers, float ageInTicks) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.eyes(EMISSIVE_TEXTURE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        float pulse = 0.58F + 0.42F * Mth.sin(ageInTicks * 0.09F);
        int fullBright = 0xF000F0;

        emitFrontQuad(consumer, m, n, -0.035F, fullBright, pulse, pulse, pulse, 1.0F);
        emitBackQuad(consumer, m, n, 0.035F, fullBright, pulse, pulse, pulse, 1.0F);
    }

    private static void emitFrontQuad(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                                      float z, int light, float r, float g, float b, float a) {
        float half = 0.5F;
        vertex(consumer, m, n, -half, -half, z, 0.0F, 1.0F, 0.0F, 0.0F, -1.0F, light, r, g, b, a);
        vertex(consumer, m, n, half, -half, z, 1.0F, 1.0F, 0.0F, 0.0F, -1.0F, light, r, g, b, a);
        vertex(consumer, m, n, half, half, z, 1.0F, 0.0F, 0.0F, 0.0F, -1.0F, light, r, g, b, a);
        vertex(consumer, m, n, -half, half, z, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, light, r, g, b, a);
    }

    private static void emitBackQuad(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                                     float z, int light, float r, float g, float b, float a) {
        float half = 0.5F;
        vertex(consumer, m, n, half, half, z, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
        vertex(consumer, m, n, -half, half, z, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
        vertex(consumer, m, n, -half, -half, z, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
        vertex(consumer, m, n, half, -half, z, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                               float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int light,
                               float r, float g, float b, float a) {
        consumer.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(n, nx, ny, nz)
                .endVertex();
    }
}
