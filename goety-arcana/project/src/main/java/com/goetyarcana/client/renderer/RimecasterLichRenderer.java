package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.FrostEliteFX;
import com.goetyarcana.client.model.RimecasterLichModel;
import com.goetyarcana.event.FrostEliteVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「凛冬霜巫（Rimecaster Lich）」原生 3D 渲染器（128x128）。
 * <ul>
 *   <li>挂载 {@link EyesLayer} 全亮发光冰冠、胸前符石、袖口符文与法杖冰核；一阶段兜帽下完全蒙面漆黑，二阶段才激活专属双眸层；</li>
 *   <li>开场前 20 ticks 自动使用 {@code entityTranslucent} 平滑浮现；</li>
 *   <li>冰盾存续期在腰腹高度环绕错落倾斜的镂空六角晶盾，受非寒冰击打时外扩白闪，绝不遮挡面部；</li>
 *   <li>死亡过载期禁止原版倒地侧翻，48 ticks 后隐藏本体由 {@code FrostEliteFX} 接管崩碎消散。</li>
 * </ul>
 */
public class RimecasterLichRenderer<T extends Mob> extends MobRenderer<T, RimecasterLichModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_lich.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_lich_glow.png"));
    private static final RenderType PHASE2_EYES = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_lich_eyes.png"));
    private static final ResourceLocation SHIELD_TEX =
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_shield.png");

    public RimecasterLichRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new RimecasterLichModel<>(ctx.bakeLayer(RimecasterLichModel.LAYER_LOCATION)), 0.95F);
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return PHASE2_EYES;
            }

            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                               float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                               float netHeadYaw, float headPitch) {
                FrostEliteFX.LichClientState st = FrostEliteFX.getState(entity.getId());
                if (st != null && st.phase2) {
                    super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount,
                            partialTicks, ageInTicks, netHeadYaw, headPitch);
                }
            }
        });
    }

    @Override
    protected float getFlipDegrees(T entity) {
        return 0.0F;
    }

    @Override
    protected RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (bodyVisible && FrostEliteFX.isLichIntroTranslucent(entity.getId())) {
            return RenderType.entityTranslucent(getTextureLocation(entity));
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        FrostEliteFX.LichClientState st = FrostEliteFX.getState(entity.getId());
        if (st != null && st.actionId == FrostEliteVisuals.ACTION_DYING) {
            int hideTick = Math.max(48, (int) (st.actionDuration * 0.94F));
            if (st.actionTick >= hideTick) {
                return;
            }
        }

        float scale = 1.42F;
        poseStack.pushPose();
        if (FrostEliteFX.isLichIntroTranslucent(entity.getId())) {
            float alpha = FrostEliteFX.getLichIntroAlpha(entity.getId(), partialTick);
            scale = Mth.lerp(alpha, 0.95F, 1.42F);
        } else if (st != null && st.actionId == FrostEliteVisuals.ACTION_DYING) {
            float p = Mth.clamp(st.actionTick / (float) Math.max(1, st.actionDuration), 0.0F, 1.0F);
            if (p >= 0.80F) {
                float over = Mth.clamp((p - 0.80F) / 0.14F, 0.0F, 1.0F);
                scale = 1.42F + over * 0.14F + Mth.sin((entity.tickCount + partialTick) * 2.6F) * 0.03F * over;
            }
        }
        poseStack.scale(scale, scale, scale);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        poseStack.popPose();

        // 冰盾存续期：腰腹高度环绕错落倾斜的镂空菱形冰晶符文盾
        if (st != null && st.shieldActive && st.shieldRatio > 0.001F && st.actionId != FrostEliteVisuals.ACTION_DYING) {
            renderOrbitingIceShield(entity, st, partialTick, poseStack, buffer);
        }
    }

    private void renderOrbitingIceShield(T entity, FrostEliteFX.LichClientState st, float partialTick,
                                         PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(SHIELD_TEX));
        float time = entity.tickCount + partialTick;
        boolean deflectFlash = st.lastShieldHitTicks > 0;
        int alpha = deflectFlash ? 252 : (int) (220 + 35 * st.shieldRatio);
        int r = deflectFlash ? 255 : 175;
        int g = deflectFlash ? 255 : 242;
        int b = 255;

        int plates = Math.max(1, (int) Math.ceil(st.shieldRatio * 6.0F));
        double orbitRadius = 1.88D + (deflectFlash ? 0.22D : 0.0D);

        poseStack.pushPose();
        poseStack.translate(0.0D, 1.58D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(time * 0.055F));

        for (int i = 0; i < plates; i++) {
            float ang = i * Mth.TWO_PI / 6.0F;
            float tiltX = (i % 2 == 0) ? 0.22F : -0.22F;
            double yStagger = ((i % 2 == 0) ? 0.08D : -0.08D) + Mth.sin(time * 0.13F + i * 1.1F) * 0.06D;

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(ang));
            poseStack.translate(0.0D, yStagger, orbitRadius);
            poseStack.mulPose(Axis.XP.rotation(tiltX));

            PoseStack.Pose last = poseStack.last();
            Matrix4f m4 = last.pose();
            Matrix3f m3 = last.normal();
            int light = 0x00F000F0;
            float hw = 0.64F;
            float hh = 0.82F;

            // 正反双面绘制，采用镂空晶盾贴图（无遮脸毛玻璃块）
            vc.vertex(m4, -hw, -hh, 0.0F).color(r, g, b, alpha).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, hw, -hh, 0.0F).color(r, g, b, alpha).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, hw, hh, 0.0F).color(r, g, b, alpha).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, -hw, hh, 0.0F).color(r, g, b, alpha).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();

            vc.vertex(m4, -hw, hh, -0.01F).color(r, g, b, alpha).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, hw, hh, -0.01F).color(r, g, b, alpha).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, hw, -hh, -0.01F).color(r, g, b, alpha).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, -hw, -hh, -0.01F).color(r, g, b, alpha).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();

            poseStack.popPose();
        }
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
