package com.goetyarcana.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「永冬霜心坠（Everwinter Heart Pendant）」零第三方依赖胸前饰品视觉渲染辅助。
 * <p>供主工程的 Curios 渲染器包装类直接调用，在穿戴者胸前渲染呼吸发光的极冰霜心挂坠。</p>
 */
public final class EverwinterPendantVisualHelper {

    private static final ResourceLocation PENDANT_TEX =
            new ResourceLocation("goetyarcana", "textures/item/everwinter_pendant.png");

    private EverwinterPendantVisualHelper() {
    }

    public static void renderOnChest(PoseStack poseStack, MultiBufferSource buffer,
                                     int packedLight, float ageInTicks) {
        float pulse = 0.85F + 0.15F * Mth.sin(ageInTicks * 0.12F);
        int c = (int) (255.0F * pulse);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(PENDANT_TEX));

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.24D, -0.145D);
        poseStack.scale(0.32F, 0.32F, 0.32F);
        PoseStack.Pose last = poseStack.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();

        vc.vertex(m4, -0.5F, 0.5F, 0.0F).color(c, 252, 255, 255).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0x00F000F0).normal(m3, 0, 0, -1).endVertex();
        vc.vertex(m4, 0.5F, 0.5F, 0.0F).color(c, 252, 255, 255).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0x00F000F0).normal(m3, 0, 0, -1).endVertex();
        vc.vertex(m4, 0.5F, -0.5F, 0.0F).color(c, 252, 255, 255).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0x00F000F0).normal(m3, 0, 0, -1).endVertex();
        vc.vertex(m4, -0.5F, -0.5F, 0.0F).color(c, 252, 255, 255).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0x00F000F0).normal(m3, 0, 0, -1).endVertex();
        poseStack.popPose();
    }
}
