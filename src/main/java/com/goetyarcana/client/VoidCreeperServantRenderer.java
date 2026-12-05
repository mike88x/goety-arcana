package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.VoidBlastBalance;
import com.goetyarcana.entity.VoidCreeperServant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 虚空苦力怕仆从渲染器：
 * 1. 新版黑曜契约印皮肤 + 动态自发光呼吸层；
 * 2. 待机轻微摇曳、瞬移准备紧绷颤动、引信非均匀鼓胀与奇点末段收缩。
 */
public class VoidCreeperServantRenderer
        extends MobRenderer<VoidCreeperServant, CreeperModel<VoidCreeperServant>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_servant.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_servant_glow.png");

    public VoidCreeperServantRenderer(EntityRendererProvider.Context context) {
        super(context, new CreeperModel<>(context.bakeLayer(ModelLayers.CREEPER)), 0.5F);
        this.addLayer(new VoidGlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidCreeperServant entity) {
        return TEXTURE;
    }

    @Override
    protected void setupRotations(VoidCreeperServant entity, PoseStack pose,
                                  float ageInTicks, float rotationYaw, float partialTicks) {
        super.setupRotations(entity, pose, ageInTicks, rotationYaw, partialTicks);
        int state = entity.getServantState();
        if (state == 0) {
            // 待机：轻微起伏 + 左右摇摆
            float breath = Mth.sin(ageInTicks * 0.09F);
            float sway = Mth.sin(ageInTicks * 0.035F);
            pose.translate(0.0D, breath * 0.025D, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(sway * 3.5F));
            pose.mulPose(Axis.ZP.rotationDegrees(sway * 1.2F));
        } else if (state == 1) {
            // 瞬移准备：小幅高频聚能微颤
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(ageInTicks * 0.90F) * 1.3F));
        } else if (state == 2) {
            // 引信倒计时：剧烈晃动
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(ageInTicks * 1.75F) * 2.6F));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(ageInTicks * 1.40F) * 1.4F));
        }
    }

    @Override
    protected void scale(VoidCreeperServant entity, PoseStack pose, float partialTick) {
        int state = entity.getServantState();
        if (state == 2) {
            float progress = Mth.clamp(
                    1.0F - (Math.max(0, entity.getFuseLeft()) - partialTick)
                            / (float) VoidBlastBalance.FUSE_TICKS,
                    0.0F, 1.0F);
            float pulse = Mth.sin(progress * Mth.PI * 8.0F) * 0.03F;
            float xz = 1.0F + 0.12F + 0.30F * progress + pulse;
            float y = 1.0F + 0.07F + 0.14F * progress - pulse * 0.45F;
            if (progress > 0.88F) {
                float collapse = (progress - 0.88F) / 0.12F;
                float pinch = 1.0F - 0.16F * collapse;
                xz *= pinch;
                y *= pinch;
            }
            pose.scale(xz, y, xz);
        } else if (state == 1) {
            float pulse = Mth.sin((entity.tickCount + partialTick) * 0.35F) * 0.015F;
            pose.scale(1.03F + pulse, 1.03F + pulse * 0.7F, 1.03F + pulse);
        }
    }

    /**
     * 契约印与双瞳自发光呼吸层。
     */
    private static final class VoidGlowLayer
            extends RenderLayer<VoidCreeperServant, CreeperModel<VoidCreeperServant>> {

        private VoidGlowLayer(VoidCreeperServantRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, VoidCreeperServant entity,
                           float limbSwing, float limbSwingAmount, float partialTicks,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            int state = entity.getServantState();
            float r = 0.92F;
            float g = 0.78F;
            float b = 1.0F;
            float alpha;

            if (state == 2) {
                float flash = (Mth.sin(ageInTicks * 1.50F) + 1.0F) * 0.5F;
                r = 0.90F + 0.10F * flash;
                g = 0.76F + 0.24F * flash;
                alpha = 0.60F + 0.40F * flash;
            } else if (state == 1) {
                float pulse = (Mth.sin(ageInTicks * 0.35F) + 1.0F) * 0.5F;
                alpha = 0.82F + 0.18F * pulse;
            } else {
                float wave = (Mth.sin(ageInTicks * 0.10F) + 1.0F) * 0.5F;
                alpha = 0.66F + 0.22F * wave;
            }

            VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
            this.getParentModel().renderToBuffer(pose, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    r, g, b, alpha);
        }
    }
}
