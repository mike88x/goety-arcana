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
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「凛冬寒晶杖（Rimecaster Glacial Staff）」V1.1 双通道 BEWLR 渲染器。
 * <ul>
 *   <li>GUI 物品栏/快捷栏以正交满格渲染清晰 2D 硬像素法杖图标；</li>
 *   <li>第一/第三人称与掉落物采用双通道 3D 渲染：寒铁杖身吃真实场景光照，杖首晶核与碎晶走自发光通道；</li>
 *   <li>第一人称右键施法时自动补偿法杖上举位移，保证晶核稳稳停在视野前方并高速共振自转。</li>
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
            renderGuiIcon(poseStack, buffer, packedOverlay);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        float time = mc.level != null ? (mc.level.getGameTime() + mc.getFrameTime()) : 0.0F;
        boolean casting = mc.player != null && mc.player.isUsingItem() && mc.player.getUseItem() == stack;
        boolean firstPerson = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

        RimecasterStaffModel staff = getModel();
        staff.setupSpin(time, casting);

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.56D, 0.5D);
        // 施法动作交给 Goety DarkStaff 父类原生手势，仅保留轻微共振颤动避免与举杖动作打架
        if (firstPerson && casting) {
            float vibX = Mth.sin(time * 1.15F) * 0.006F;
            float vibY = Mth.cos(time * 1.45F) * 0.006F;
            poseStack.translate(vibX, vibY, 0.0D);
        }
        poseStack.scale(1.0F, -1.0F, -1.0F);

        // 通道 1：寒铁杖身与四合抱爪（跟随真实场景光影）
        VertexConsumer bodyVc = buffer.getBuffer(RenderType.entityCutoutNoCull(STAFF_3D_TEX));
        staff.renderBodyToBuffer(poseStack, bodyVc, packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F);

        // 通道 2：杖首极冰晶核与浮冰碎晶（全自发光冷芒，施法时微亮呼吸）
        float glow = casting ? (0.92F + 0.08F * Mth.sin(time * 0.55F)) : 0.96F;
        VertexConsumer crystalVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(STAFF_3D_TEX));
        staff.renderCrystalToBuffer(poseStack, crystalVc, 0x00F000F0, OverlayTexture.NO_OVERLAY, glow, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
    }

    private static void renderGuiIcon(PoseStack poseStack, MultiBufferSource buffer, int packedOverlay) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(ICON_TEX));
        poseStack.pushPose();
        PoseStack.Pose last = poseStack.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        vc.vertex(m4, 0.0F, 0.0F, 0.5F).color(255, 255, 255, 255).uv(0.0F, 1.0F).overlayCoords(packedOverlay).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 1.0F, 0.0F, 0.5F).color(255, 255, 255, 255).uv(1.0F, 1.0F).overlayCoords(packedOverlay).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 1.0F, 1.0F, 0.5F).color(255, 255, 255, 255).uv(1.0F, 0.0F).overlayCoords(packedOverlay).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 0.0F, 1.0F, 0.5F).color(255, 255, 255, 255).uv(0.0F, 0.0F).overlayCoords(packedOverlay).uv2(light).normal(m3, 0, 0, 1).endVertex();
        poseStack.popPose();
    }
}
