package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.SoulFormVisualHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * 灵魂濒死形态 — 周身流动苍蓝残魂气场外晕层（MC 1.20.1 / Forge 原生）。
 *
 * 特点：
 * - 平时在身体外 1.08x 向上升腾流动苍蓝灵焰；
 * - 最后 3 秒流速加快、略微向外扩散并泛白，最后 1 秒随玩家本体一起彻底羽化淡出至 0！
 */
public class SoulFormAuraLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation AURA_TEX =
            new ResourceLocation("goetyarcana", "textures/entity/soul_form_aura.png");

    public SoulFormAuraLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       T entity, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        float remain = SoulFormVisualHandler.getRemainRatio(entity);
        if (remain < 0.0F) return;

        // 最后 15%（1.5 秒）随玩家本体一起彻底羽化消散至 0
        float fadeOut = remain < 0.15F ? (remain / 0.15F) : 1.0F;
        if (fadeOut <= 0.01F) return;

        boolean urgent = remain <= 0.30F;
        float speed = urgent ? 0.055F : 0.025F;
        float scrollU = ageInTicks * 0.008F;
        float scrollV = -ageInTicks * speed; // 负向 V 滚动 = 灵焰向上升腾！

        float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * (urgent ? 0.55F : 0.22F));
        float intensity = (0.48F + 0.22F * pulse) * fadeOut;

        float r = (urgent ? 0.72F : 0.32F) * intensity;
        float g = (urgent ? 0.96F : 0.84F) * intensity;
        float b = 1.00F * intensity;

        // 以脚底 (y=1.50F) 为锚点：脚底不穿地，X/Z 1.16x 包裹盔甲，Y 1.05x 贴合头顶，临近消散微膨
        float expandXZ = 1.16F + (1.0F - remain) * 0.06F;
        float expandY = 1.05F + (1.0F - remain) * 0.03F;

        poseStack.pushPose();
        poseStack.translate(0.0F, 1.50F, 0.0F);
        poseStack.scale(expandXZ, expandY, expandXZ);
        poseStack.translate(0.0F, -1.50F, 0.0F);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.energySwirl(AURA_TEX, scrollU, scrollV));
        this.getParentModel().renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                r, g, b, 1.0F
        );
        poseStack.popPose();
    }
}
