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
 *   <li>挂载 {@link EyesLayer} 全亮发光眼眸、冰冠、胸前符石、袖口符文与法杖冰核；</li>
 *   <li>开场前 20 ticks 自动使用 {@code entityTranslucent} 平滑浮现；</li>
 *   <li>冰盾存续期直接渲染 6 面环绕公转半透明寒冰盾板，受非寒冰击打时白青爆闪；</li>
 *   <li>死亡过载期禁止原版倒地侧翻，48 ticks 后隐藏本体由 {@code FrostEliteFX} 接管崩碎消散。</li>
 * </ul>
 */
public class RimecasterLichRenderer<T extends Mob> extends MobRenderer<T, RimecasterLichModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_lich.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/rimecaster_lich_glow.png"));
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    public RimecasterLichRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new RimecasterLichModel<>(ctx.bakeLayer(RimecasterLichModel.LAYER_LOCATION)), 0.72F);
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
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
        if (st != null && st.actionId == FrostEliteVisuals.ACTION_DYING && st.actionTick >= 48) {
            return;
        }

        float scale = 1.15F;
        poseStack.pushPose();
        if (FrostEliteFX.isLichIntroTranslucent(entity.getId())) {
            float alpha = FrostEliteFX.getLichIntroAlpha(entity.getId(), partialTick);
            scale = Mth.lerp(alpha, 0.82F, 1.15F);
        }
        poseStack.scale(scale, scale, scale);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        poseStack.popPose();

        // 冰盾存续期：环绕巫妖躯体的 6 面六角冰晶盾板 + 极寒护壳
        if (st != null && st.shieldActive && st.shieldRatio > 0.001F && st.actionId != FrostEliteVisuals.ACTION_DYING) {
            renderOrbitingIceShield(entity, st, partialTick, poseStack, buffer);
        }
    }

    private void renderOrbitingIceShield(T entity, FrostEliteFX.LichClientState st, float partialTick,
                                         PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float time = entity.tickCount + partialTick;
        boolean deflectFlash = st.lastShieldHitTicks > 0;
        int baseAlpha = deflectFlash ? 165 : (int) (78 + 42 * st.shieldRatio);
        int r = deflectFlash ? 235 : 96;
        int g = deflectFlash ? 252 : 226;
        int b = 255;

        int plates = Math.max(2, (int) Math.ceil(st.shieldRatio * 6.0F));
        poseStack.pushPose();
        poseStack.translate(0.0D, 1.25D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(time * 0.045F));

        for (int i = 0; i < plates; i++) {
            float ang = i * Mth.TWO_PI / 6.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(ang));
            poseStack.translate(0.0D, Mth.sin(time * 0.12F + i) * 0.08D, 1.32D);

            PoseStack.Pose last = poseStack.last();
            Matrix4f m4 = last.pose();
            Matrix3f m3 = last.normal();
            int light = 0x00F000F0;
            float hw = 0.42F;
            float hh = 0.68F;

            // 正反两面均绘制防单面剔除
            vc.vertex(m4, -hw, -hh, 0.0F).color(r, g, b, baseAlpha).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, hw, -hh, 0.0F).color(r, g, b, baseAlpha).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, hw * 0.72F, hh, 0.0F).color(220, 252, 255, Math.min(255, baseAlpha + 35)).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
            vc.vertex(m4, -hw * 0.72F, hh, 0.0F).color(220, 252, 255, Math.min(255, baseAlpha + 35)).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();

            vc.vertex(m4, -hw * 0.72F, hh, -0.01F).color(220, 252, 255, baseAlpha).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, hw * 0.72F, hh, -0.01F).color(220, 252, 255, baseAlpha).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, hw, -hh, -0.01F).color(r, g, b, baseAlpha).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
            vc.vertex(m4, -hw, -hh, -0.01F).color(r, g, b, baseAlpha).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();

            poseStack.popPose();
        }
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
