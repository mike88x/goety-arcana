package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.RimecasterStaffModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「凛冬寒晶杖（Rimecaster Glacial Staff）」原版 BEWLR 渲染器。
 * <ul>
 *   <li>GUI 物品栏/快捷栏显示清晰 32x32 硬像素法杖图标；</li>
 *   <li>第一/第三人称与掉落物使用 3D 法杖模型，杖首菱形冰晶核实时自转并微光呼吸。</li>
 * </ul>
 */
public final class RimecasterStaffRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation ICON_TEX =
            new ResourceLocation("goetyarcana", "textures/item/rimecaster_staff.png");
    private static final ResourceLocation STAFF_3D_TEX =
            new ResourceLocation("goetyarcana", "textures/item/rimecaster_staff_3d.png");

    private static RimecasterStaffRenderer instance;
    private RimecasterStaffModel model;

    private RimecasterStaffRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                Minecraft.getInstance().getEntityModels());
    }

    public static RimecasterStaffRenderer getInstance() {
        if (instance == null) {
            instance = new RimecasterStaffRenderer();
        }
        return instance;
    }

    private RimecasterStaffModel getModel() {
        if (this.model == null) {
            this.model = new RimecasterStaffModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(RimecasterStaffModel.LAYER_LOCATION));
        }
        return this.model;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (ctx == ItemDisplayContext.GUI) {
            renderGuiIcon(poseStack, buffer);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        float time = mc.level != null ? (mc.level.getGameTime() + mc.getFrameTime()) : 0.0F;
        RimecasterStaffModel staff = getModel();
        staff.setupSpin(time);

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.55D, 0.5D);
        poseStack.scale(1.0F, -1.0F, -1.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(STAFF_3D_TEX));
        staff.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
    }

    private static void renderGuiIcon(PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(ICON_TEX));
        poseStack.pushPose();
        PoseStack.Pose last = poseStack.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        vc.vertex(m4, 0.0F, 0.0F, 0.5F).color(255, 255, 255, 255).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 1.0F, 0.0F, 0.5F).color(255, 255, 255, 255).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 1.0F, 1.0F, 0.5F).color(255, 255, 255, 255).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 0.0F, 1.0F, 0.5F).color(255, 255, 255, 255).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        poseStack.popPose();
    }
}
