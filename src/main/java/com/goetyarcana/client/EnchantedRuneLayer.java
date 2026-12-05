package com.goetyarcana.client;

import com.goetyarcana.entity.VoidCreeperServant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * 附魔虚空苦力怕的三相位流动奥术符文光层（定稿双色混搭版：清透冰青 -> 冰白）：
 * 三组错峰正弦波随待机 / 瞬移蓄能 / 引信加速涌动，引信阶段保留高能底光闪耀。
 */
public class EnchantedRuneLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {

    private final ResourceLocation texture;
    private final float phase;

    public EnchantedRuneLayer(RenderLayerParent<T, M> parent, ResourceLocation texture, float phase) {
        super(parent);
        this.texture = texture;
        this.phase = phase;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
                       float limbSwing, float limbSwingAmount, float partialTicks,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        int state = entity instanceof VoidCreeperServant servant ? servant.getServantState() : 0;
        float speed = state == 2 ? 0.24F : (state == 1 ? 0.11F : 0.055F);

        float wave = (Mth.sin(ageInTicks * speed + this.phase) + 1.0F) * 0.5F;
        if (state < 2 && wave < 0.07F) {
            return;
        }

        float fade = state == 2
                ? 0.42F + 0.58F * wave
                : (float) Math.pow((wave - 0.07F) / 0.93F, 1.45F);
        if (state == 1) {
            fade = Mth.clamp(fade * 0.85F + 0.15F, 0.0F, 1.0F);
        }

        // 适配冰青贴图的清透冰青 -> 冰白染色，不压暗原本的青色亮度
        float red = 0.22F + 0.72F * fade;
        float green = 0.70F + 0.30F * fade;
        float blue = 0.88F + 0.12F * fade;
        float alpha = Mth.clamp(fade, 0.0F, 1.0F);

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucentEmissive(this.texture));
        this.getParentModel().renderToBuffer(pose, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                red, green, blue, alpha);
    }
}
