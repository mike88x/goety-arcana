package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.OmniforgeRevenantModel;
import com.goetyarcana.entity.OmniforgeAttack;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * TODO 10 终极 Boss「万法织骸（Omniforge Revenant）」原生 3D 渲染器。
 * <p>严格纯原生：全彩自发光走 entityTranslucentEmissive，地面预警法阵走 entityTranslucent，零 Mixin / 零 Shader / 零加法混合。</p>
 */
public final class OmniforgeRenderer extends MobRenderer<OmniforgeRevenantEntity, OmniforgeRevenantModel> {

    private static final ResourceLocation BASE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_revenant.png");
    private static final ResourceLocation GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_revenant_glow.png");
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final int RING_SEGS = 40;

    public OmniforgeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new OmniforgeRevenantModel(bakeOrFallback(ctx)), 1.35F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, OmniforgeRevenantEntity entity,
                               float limbSwing, float limbSwingAmount, float partialTick,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                float alpha = entity.state() == OmniforgeRevenantEntity.BANISHING
                        ? Mth.clamp(1.0F - (entity.actionTick() - 105.0F) / 35.0F, 0.15F, 1.0F)
                        : 0.96F;
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(GLOW_TEX));
                this.getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    private static ModelPart bakeOrFallback(EntityRendererProvider.Context ctx) {
        try {
            return ctx.bakeLayer(OmniforgeRevenantModel.LAYER_LOCATION);
        } catch (Throwable ignored) {
            return OmniforgeRevenantModel.createBodyLayer().bakeRoot();
        }
    }

    @Override
    protected float getFlipDegrees(OmniforgeRevenantEntity entity) {
        return 0.0F;
    }

    @Override
    protected void scale(OmniforgeRevenantEntity entity, PoseStack ps, float partialTick) {
        float s = 1.28F;
        if (entity.state() == OmniforgeRevenantEntity.TRANSITION) {
            s *= 1.0F + Mth.sin((entity.tickCount + partialTick) * 0.45F) * 0.06F;
        } else if (entity.state() == OmniforgeRevenantEntity.BANISHING) {
            float p = Mth.clamp((entity.actionTick() + partialTick) / 140.0F, 0.0F, 1.0F);
            float shrink = Mth.lerp(p * p, 1.0F, 0.18F);
            ps.translate(0.0D, p * 1.85D, 0.0D);
            ps.scale(s * shrink, s * Mth.lerp(p, 1.0F, 1.25F) * shrink, s * shrink);
            return;
        }
        ps.scale(s, s, s);
    }

    @Override
    public void render(OmniforgeRevenantEntity entity, float entityYaw, float partialTick, PoseStack ps,
                       MultiBufferSource buf, int packedLight) {
        super.render(entity, entityYaw, partialTick, ps, buf, packedLight);
        if (entity.state() == OmniforgeRevenantEntity.COMBAT) {
            OmniforgeAttack atk = entity.attack();
            if (atk != null) {
                renderTelegraphZones(entity, atk, partialTick, ps, buf);
            }
        }
    }

    private void renderTelegraphZones(OmniforgeRevenantEntity entity, OmniforgeAttack atk,
                                      float partialTick, PoseStack ps, MultiBufferSource buf) {
        float progress = Mth.clamp((entity.actionTick() + partialTick) / (float) Math.max(1, atk.windup), 0.0F, 1.0F);
        int rgb = atk.color;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        boolean flash = atk.heavy && (atk.windup - entity.actionTick()) <= 6 && (entity.actionTick() % 2 == 0);
        if (flash) {
            r = 1.0F;
            g = 0.96F;
            b = 0.80F;
        }

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        for (OmniforgeAttack.Zone zone : atk.zones(entity.aim())) {
            Vec3 c = zone.center();
            float cx = (float) (c.x - ex);
            float cy = (float) (c.y - ey + 0.07D);
            float cz = (float) (c.z - ez);
            float outer = (float) zone.outer();
            float inner = (float) zone.inner();

            // 外预警环
            drawRing(vc, mat, cx, cy, cz, Math.max(0.1F, outer - 0.14F), outer, r, g, b, flash ? 0.92F : 0.72F);
            // 内安全圈环（如 ECLIPSE / POLAR_RING）
            if (inner > 0.15F) {
                drawRing(vc, mat, cx, cy, cz, inner, inner + 0.14F, r, g, b, 0.58F);
            }
            // 充能扩散提示环
            float fillR = Mth.lerp(progress, inner, outer);
            drawRing(vc, mat, cx, cy, cz, Math.max(inner, fillR - 0.22F), fillR, r, g, b,
                    (atk.heavy ? 0.42F : 0.28F) + progress * 0.22F);
        }
        ps.popPose();
    }

    private static void drawRing(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz,
                                 float rIn, float rOut, float r, float g, float b, float a) {
        for (int i = 0; i < RING_SEGS; i++) {
            float a0 = (float) (i * (Math.PI * 2.0D / RING_SEGS));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0D / RING_SEGS));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitV(vc, mat, cx + c0 * rIn, cy, cz + s0 * rIn, r, g, b, a);
            emitV(vc, mat, cx + c0 * rOut, cy, cz + s0 * rOut, r, g, b, a);
            emitV(vc, mat, cx + c1 * rOut, cy, cz + s1 * rOut, r, g, b, a);
            emitV(vc, mat, cx + c1 * rIn, cy, cz + s1 * rIn, r, g, b, a);
        }
    }

    private static void emitV(VertexConsumer vc, Matrix4f mat, float x, float y, float z,
                              float r, float g, float b, float a) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(0.5F, 0.5F)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(OmniforgeRevenantEntity entity) {
        return BASE_TEX;
    }
}
