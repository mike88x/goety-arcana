package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SoulBulwarkModel;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 蚀魂重卫（goetyarcana:soul_bulwark）V6 渲染器：
 * 128x128 本体 + 深板岩石眠雕像 + 常态青蓝发光层 + 狂暴炽烈绯紫/暗红发光层（零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class SoulBulwarkRenderer extends MobRenderer<SoulBulwarkEntity, SoulBulwarkModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark.png");
    private static final ResourceLocation TEXTURE_STATUE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark_statue.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark_glow.png");
    private static final ResourceLocation GLOW_ENRAGED =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark_glow_enraged.png");

    public SoulBulwarkRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulBulwarkModel(context.bakeLayer(SoulBulwarkModel.LAYER_LOCATION)), 0.68F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               SoulBulwarkEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                // 雕像态完全熄灭
                if (entity.isDormant()) {
                    return;
                }
                // 苏醒激活期：前 35% 熄灭，后 65% 青蓝魂光渐燃点亮
                int awaken = entity.getAwakenTicks();
                if (awaken > 0) {
                    float p = Mth.clamp(1.0F - awaken / 36.0F, 0.0F, 1.0F);
                    if (p < 0.35F) return;
                    float alpha = Mth.clamp((p - 0.35F) / 0.65F, 0.0F, 1.0F);
                    renderGlow(poseStack, buffer, GLOW, alpha);
                    return;
                }
                // 专属死亡演出发光变化
                int deathTicks = entity.getDeathAnimTicks();
                if (deathTicks > 0 || entity.isDeadOrDying()) {
                    if (entity.isEnraged()) {
                        float dp = Mth.clamp(deathTicks / 48.0F, 0.0F, 1.0F);
                        if (dp < 0.50F) {
                            float flash = 0.72F + 0.28F * Math.abs(Mth.sin(ageInTicks * 1.4F));
                            renderGlow(poseStack, buffer, GLOW_ENRAGED, flash);
                        } else {
                            float fade = Mth.clamp(1.0F - (dp - 0.50F) / 0.38F, 0.0F, 1.0F);
                            renderGlow(poseStack, buffer, GLOW_ENRAGED, fade);
                        }
                    } else {
                        float dp = Mth.clamp(deathTicks / 36.0F, 0.0F, 1.0F);
                        float fade = Mth.clamp(1.0F - dp, 0.0F, 1.0F);
                        renderGlow(poseStack, buffer, GLOW, fade * 0.85F);
                    }
                    return;
                }
                // 殉情狂暴变身交叉淡入淡出（按 32t 归一化，兼容旧 24t）
                int enrageAnim = entity.getEnrageAnimTicks();
                if (enrageAnim > 0) {
                    float t = Mth.clamp(1.0F - enrageAnim / 32.0F, 0.0F, 1.0F);
                    renderGlow(poseStack, buffer, GLOW, 1.0F - t);
                    renderGlow(poseStack, buffer, GLOW_ENRAGED, t);
                    return;
                }
                if (entity.isEnraged()) {
                    float pulse = 0.78F + 0.22F * (0.5F + 0.5F * Mth.sin(ageInTicks * 0.35F));
                    float alpha = entity.shieldBroken() ? 0.58F : pulse;
                    renderGlow(poseStack, buffer, GLOW_ENRAGED, alpha);
                    return;
                }
                float alpha;
                if (entity.shieldBroken()) {
                    alpha = 0.42F;
                } else if (entity.getGuardFlashTicks() > 0 || entity.getSlamTicks() > 0) {
                    alpha = 1.0F;
                } else {
                    alpha = 0.78F + 0.16F * Mth.sin(ageInTicks * 0.10F);
                }
                renderGlow(poseStack, buffer, GLOW, Mth.clamp(alpha, 0.0F, 1.0F));
            }

            private void renderGlow(PoseStack poseStack, MultiBufferSource buffer, ResourceLocation tex, float alpha) {
                if (alpha <= 0.02F) return;
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(tex));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    @Override
    protected float getFlipDegrees(SoulBulwarkEntity entity) {
        return 0.0F;
    }

    @Override
    protected void scale(SoulBulwarkEntity entity, PoseStack poseStack, float partialTick) {
        float s = entity.isEnraged() ? 1.14F : 1.08F;
        poseStack.scale(s, s, s);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulBulwarkEntity entity) {
        if (entity.isDormant() || entity.getAwakenTicks() > 22) {
            return TEXTURE_STATUE;
        }
        return TEXTURE;
    }
}
