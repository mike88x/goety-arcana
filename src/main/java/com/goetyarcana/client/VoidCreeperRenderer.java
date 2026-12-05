package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.VoidBlastBalance;
import com.goetyarcana.entity.VoidCreeper;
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
 * 野生虚空苦力怕渲染器：
 * 1. 独立黑曜深渊皮肤 + 发光裂隙层；
 * 2. 对视读条（alert）渐进吸气膨大 + 压抑微颤 + 瞳孔/裂隙逐级高亮；
 * 3. 引信阶段非均匀横向膨胀与末段奇点坍缩形变，无缝衔接第四批黑洞爆炸特效。
 */
public class VoidCreeperRenderer extends MobRenderer<VoidCreeper, CreeperModel<VoidCreeper>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_glow.png");

    public VoidCreeperRenderer(EntityRendererProvider.Context context) {
        super(context, new CreeperModel<>(context.bakeLayer(ModelLayers.CREEPER)), 0.5F);
        this.addLayer(new VoidGlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidCreeper entity) {
        return TEXTURE;
    }

    @Override
    protected void setupRotations(VoidCreeper entity, PoseStack pose, float ageInTicks,
                                  float rotationYaw, float partialTicks) {
        super.setupRotations(entity, pose, ageInTicks, rotationYaw, partialTicks);
        if (entity.isAngry()) {
            // 引信阶段：高频压迫抖动
            float shake = Mth.sin(ageInTicks * 1.65F) * 2.4F;
            pose.mulPose(Axis.ZP.rotationDegrees(shake));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(ageInTicks * 1.35F) * 1.4F));
            return;
        }
        float alert = Mth.clamp(entity.getAlert() / (float) VoidBlastBalance.VOID_CREEPER_STARE_TICKS, 0.0F, 1.0F);
        if (alert > 0.02F) {
            // 对视警惕：随对视进度渐强的发紧震颤
            float intensity = alert * alert;
            float tremor = Mth.sin(ageInTicks * (0.45F + 0.85F * alert)) * (1.8F * intensity);
            pose.translate(0.0D, Math.sin(ageInTicks * 0.14F) * 0.015D, 0.0D);
            pose.mulPose(Axis.ZP.rotationDegrees(tremor));
            pose.mulPose(Axis.YP.rotationDegrees(Mth.cos(ageInTicks * 0.28F) * (1.5F * intensity)));
        } else {
            // 常态待机：极沉稳的深渊缓呼吸
            float breath = Mth.sin(ageInTicks * 0.065F);
            pose.translate(0.0D, breath * 0.015D, 0.0D);
        }
    }

    @Override
    protected void scale(VoidCreeper entity, PoseStack pose, float partialTick) {
        if (entity.isAngry()) {
            float progress = Mth.clamp(
                    1.0F - (Math.max(0, entity.getFuse()) - partialTick)
                            / (float) VoidBlastBalance.VOID_CREEPER_FUSE_TICKS,
                    0.0F, 1.0F);
            float pulse = Mth.sin(progress * Mth.PI * 10.0F) * 0.035F;
            float xz = 1.0F + 0.14F + 0.34F * progress + pulse;
            float y = 1.0F + 0.08F + 0.16F * progress - pulse * 0.5F;
            // 临界最后 10% 向奇点微缩聚能，衔接自爆黑洞
            if (progress > 0.90F) {
                float collapse = (progress - 0.90F) / 0.10F;
                float pinch = 1.0F - 0.18F * collapse;
                xz *= pinch;
                y *= pinch;
            }
            pose.scale(xz, y, xz);
            return;
        }
        float alert = Mth.clamp(entity.getAlert() / (float) VoidBlastBalance.VOID_CREEPER_STARE_TICKS, 0.0F, 1.0F);
        if (alert > 0.01F) {
            // 对视读条期间身体缓慢吸气鼓起
            float pulse = Mth.sin((entity.tickCount + partialTick) * 0.22F) * (0.014F * alert);
            float swell = 0.09F * alert + pulse;
            pose.scale(1.0F + swell, 1.0F + swell * 0.72F, 1.0F + swell);
        }
    }

    /**
     * 自发光与状态呼吸层：利用 alert 与 fuse 驱动裂隙和双瞳亮度渐进暴走。
     */
    private static final class VoidGlowLayer
            extends RenderLayer<VoidCreeper, CreeperModel<VoidCreeper>> {

        private VoidGlowLayer(VoidCreeperRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, VoidCreeper entity,
                           float limbSwing, float limbSwingAmount, float partialTicks,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            float r;
            float g;
            float b;
            float alpha;

            if (entity.isAngry()) {
                // 引信期：高频紫白爆闪
                float flash = (Mth.sin(ageInTicks * 1.45F) + 1.0F) * 0.5F;
                r = 0.90F + 0.10F * flash;
                g = 0.72F + 0.24F * flash;
                b = 1.0F;
                alpha = 0.65F + 0.35F * flash;
            } else {
                float alert = Mth.clamp(
                        entity.getAlert() / (float) VoidBlastBalance.VOID_CREEPER_STARE_TICKS,
                        0.0F, 1.0F);
                float wave = (Mth.sin(ageInTicks * (0.08F + 0.20F * alert)) + 1.0F) * 0.5F;
                r = Mth.lerp(alert, 0.84F, 1.0F);
                g = Mth.lerp(alert, 0.66F, 0.90F);
                b = 1.0F;
                alpha = Mth.clamp(0.58F + 0.16F * wave + 0.32F * alert, 0.0F, 1.0F);
            }

            VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
            this.getParentModel().renderToBuffer(pose, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    r, g, b, alpha);
        }
    }
}
