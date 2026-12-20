package com.goetyarcana.client.renderer;

import com.goetyarcana.entity.SanctumGateEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class SanctumGateRenderer extends EntityRenderer<SanctumGateEntity> {
    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "textures/misc/white.png");

    public SanctumGateRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override public ResourceLocation getTextureLocation(SanctumGateEntity gate) { return WHITE; }

    @Override
    public void render(SanctumGateEntity gate, float yaw, float partial, PoseStack stack,
                       MultiBufferSource buffers, int light) {
        stack.pushPose();
        stack.translate(0, 1.5, 0);
        if (gate.alongX()) stack.mulPose(Axis.YP.rotationDegrees(90));
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        float age = gate.tickCount + partial;
        float pulse = 0.5F + 0.5F * Mth.sin(age * (gate.enraged() ? 0.22F : 0.11F));
        int color = gate.enraged() ? 0xff285e : 0x20e6ff;
        int core = gate.enraged() ? 0xffb2df : 0xbfffff;
        panel(stack, out, 0, 0, 1.5F, 1.5F, color, 48 + (int)(16 * pulse));
        for (int i = -5; i <= 5; i++) {
            panel(stack, out, i * 0.25F, 0, 0.012F, 1.5F, color,
                    58 + (int)(30 * Mth.sin(age * 0.12F + Math.abs(i))));
        }
        for (int i = 0; i < 4; i++) {
            panel(stack, out, 0, 1.44F, 1.5F, 0.06F, color, 120);
            panel(stack, out, 0, 1.43F, 1.43F, 0.012F, core, 200);
            stack.mulPose(Axis.ZP.rotationDegrees(90));
        }
        stack.mulPose(Axis.ZP.rotationDegrees(45));
        panel(stack, out, 0, 0, 0.19F, 0.19F, core, 180 + (int)(70 * pulse));
        for (int i = 0; i < 4; i++) {
            panel(stack, out, 0, 0.45F, 0.46F, 0.02F, core, 235);
            panel(stack, out, 0, 0.58F, 0.6F, 0.025F, color, 210);
            panel(stack, out, 1.18F, 0, 0.59F, 0.017F, color, 175);
            stack.mulPose(Axis.ZP.rotationDegrees(90));
        }
        stack.popPose();
    }

    private static void panel(PoseStack stack, VertexConsumer out, float x, float y, float w, float h,
                              int rgb, int alpha) {
        for (int i = 0; i < 4; i++) {
            out.vertex(stack.last().pose(), x + (i == 0 || i == 3 ? -w : w), y + (i < 2 ? -h : h), 0)
                    .color(rgb >> 16, rgb >> 8 & 255, rgb & 255, alpha).uv(0.5F, 0.5F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(stack.last().normal(), 0, 0, 1).endVertex();
        }
    }
}
