package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.VoidBlastBalance;
import com.goetyarcana.entity.EnchantedVoidCreeperServant;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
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
 * 附魔虚空苦力怕仆从渲染器（定稿双色混搭版：内冰青符文 + 外紫白裂隙细电丝）：
 * 1. 冷靛黑曜凹刻底壳；
 * 2. 三相位冰青-冰白流动奥术符文（从四足涌向头冠）；
 * 3. 冰青白双瞳与胸口奥术中枢呼吸发光层；
 * 4. 复用原版 CREEPER_ARMOR 的 64×32 真透明底紫白裂隙细电丝护膜（采用仅写颜色不写深度的自定义 swirl RenderType，零 Z-Buffer 遮挡）。
 */
public class EnchantedVoidCreeperServantRenderer
        extends MobRenderer<EnchantedVoidCreeperServant, CreeperModel<EnchantedVoidCreeperServant>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_enchanted.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_enchanted_glow.png");
    private static final ResourceLocation ARC_SHELL =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_creeper_enchanted_arc.png");

    public EnchantedVoidCreeperServantRenderer(EntityRendererProvider.Context context) {
        super(context, new CreeperModel<>(context.bakeLayer(ModelLayers.CREEPER)), 0.5F);
        this.addLayer(new EnchantedRuneLayer<>(this, runes(0), 0.0F));
        this.addLayer(new EnchantedRuneLayer<>(this, runes(1), 2.0944F));
        this.addLayer(new EnchantedRuneLayer<>(this, runes(2), 4.1888F));
        this.addLayer(new EnchantedGlowLayer(this));
        this.addLayer(new VoidArcShellLayer(this, context));
    }

    private static ResourceLocation runes(int index) {
        return new ResourceLocation(GoetyArcanaMod.MOD_ID,
                "textures/entity/void_creeper_enchanted_runes_" + index + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(EnchantedVoidCreeperServant entity) {
        return TEXTURE;
    }

    @Override
    protected void setupRotations(EnchantedVoidCreeperServant entity, PoseStack pose,
                                  float ageInTicks, float rotationYaw, float partialTicks) {
        super.setupRotations(entity, pose, ageInTicks, rotationYaw, partialTicks);
        int state = entity.getServantState();
        if (state == 0) {
            float breath = Mth.sin(ageInTicks * 0.09F);
            float sway = Mth.sin(ageInTicks * 0.035F);
            pose.translate(0.0D, breath * 0.025D, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(sway * 3.5F));
            pose.mulPose(Axis.ZP.rotationDegrees(sway * 1.2F));
        } else if (state == 1) {
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(ageInTicks * 1.05F) * 1.5F));
        } else if (state == 2) {
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(ageInTicks * 1.95F) * 2.8F));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(ageInTicks * 1.55F) * 1.6F));
        }
    }

    @Override
    protected void scale(EnchantedVoidCreeperServant entity, PoseStack pose, float partialTick) {
        int state = entity.getServantState();
        if (state == 2) {
            float progress = Mth.clamp(
                    1.0F - (Math.max(0, entity.getFuseLeft()) - partialTick)
                            / (float) VoidBlastBalance.FUSE_TICKS,
                    0.0F, 1.0F);
            float pulse = Mth.sin(progress * Mth.PI * 10.0F) * 0.035F;
            float xz = 1.0F + 0.13F + 0.32F * progress + pulse;
            float y = 1.0F + 0.08F + 0.15F * progress - pulse * 0.45F;
            if (progress > 0.88F) {
                float collapse = (progress - 0.88F) / 0.12F;
                float pinch = 1.0F - 0.18F * collapse;
                xz *= pinch;
                y *= pinch;
            }
            pose.scale(xz, y, xz);
        } else if (state == 1) {
            float pulse = Mth.sin((entity.tickCount + partialTick) * 0.40F) * 0.018F;
            pose.scale(1.04F + pulse, 1.04F + pulse * 0.7F, 1.04F + pulse);
        }
    }

    /**
     * 冰青白双瞳与胸口奥术中枢发光层。
     */
    private static final class EnchantedGlowLayer
            extends RenderLayer<EnchantedVoidCreeperServant, CreeperModel<EnchantedVoidCreeperServant>> {

        private EnchantedGlowLayer(EnchantedVoidCreeperServantRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, EnchantedVoidCreeperServant entity,
                           float limbSwing, float limbSwingAmount, float partialTicks,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            int state = entity.getServantState();
            float r = 0.75F;
            float g = 0.96F;
            float b = 1.0F;
            float alpha;

            if (state == 2) {
                float flash = (Mth.sin(ageInTicks * 1.65F) + 1.0F) * 0.5F;
                r = 0.72F + 0.28F * flash;
                g = 0.94F + 0.06F * flash;
                alpha = 0.68F + 0.32F * flash;
            } else if (state == 1) {
                float pulse = (Mth.sin(ageInTicks * 0.40F) + 1.0F) * 0.5F;
                alpha = 0.85F + 0.15F * pulse;
            } else {
                float wave = (Mth.sin(ageInTicks * 0.12F) + 1.0F) * 0.5F;
                alpha = 0.78F + 0.20F * wave;
            }

            VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
            this.getParentModel().renderToBuffer(pose, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    r, g, b, alpha);
        }
    }

    /**
     * 复用原版 ModelLayers.CREEPER_ARMOR 的 64×32 真透明底裂隙细电丝护膜，克制通透且无深缓冲遮挡。
     */
    private static final class VoidArcShellLayer
            extends RenderLayer<EnchantedVoidCreeperServant, CreeperModel<EnchantedVoidCreeperServant>> {

        private final CreeperModel<EnchantedVoidCreeperServant> armorModel;

        private VoidArcShellLayer(EnchantedVoidCreeperServantRenderer parent,
                                  EntityRendererProvider.Context context) {
            super(parent);
            this.armorModel = new CreeperModel<>(context.bakeLayer(ModelLayers.CREEPER_ARMOR));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, EnchantedVoidCreeperServant entity,
                           float limbSwing, float limbSwingAmount, float partialTicks,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            int state = entity.getServantState();
            float speed = state == 2 ? 0.028F : (state == 1 ? 0.016F : 0.009F);
            float uOffset = (ageInTicks * speed) % 1.0F;
            float vOffset = (ageInTicks * speed * 0.65F) % 1.0F;

            // 状态越高，紫白裂隙细电丝越亮越急促；待机保持轻薄紫烟细丝感
            float r = state == 2 ? 0.94F : (state == 1 ? 0.68F : 0.48F);
            float g = state == 2 ? 0.74F : (state == 1 ? 0.46F : 0.30F);
            float b = state == 2 ? 1.00F : (state == 1 ? 0.84F : 0.62F);

            this.getParentModel().copyPropertiesTo(this.armorModel);
            this.armorModel.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTicks);
            this.armorModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            VertexConsumer consumer = buffers.getBuffer(VoidArcRenderType.create(ARC_SHELL, uOffset, vOffset));
            this.armorModel.renderToBuffer(pose, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    r, g, b, 1.0F);
        }
    }

    /**
     * 与原版 RenderType.energySwirl 等效，但将 WriteMaskState 改为 COLOR_WRITE（仅写颜色、不写深度缓冲），
     * 保留 LEQUAL_DEPTH_TEST，彻底根治 CREEPER_ARMOR 外扩壳体向 Z-Buffer 写入隐形墙挖穿后排实体的问题。
     */
    private static final class VoidArcRenderType extends RenderType {

        private VoidArcRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                  int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                  Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType create(ResourceLocation texture, float uOffset, float vOffset) {
            return RenderType.create(
                    "goetyarcana_void_arc_swirl",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENERGY_SWIRL_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTexturingState(new OffsetTexturingStateShard(uOffset, vOffset))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            );
        }
    }
}
