package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.goetyarcana.client.model.ShriekmawModel;
import com.goetyarcana.event.ShriekPhase3Visuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 独特异形武器「骸啸裂颚（Shriekmaw）」原版 BEWLR 动态活体 3D 渲染器。
 * <ul>
 *   <li>GUI 物品栏/快捷栏：显示清晰锐利的 16x16 原生 2D 图标（反噬充能态带紫青脉动边框）；</li>
 *   <li>第一/第三人称手持：实时驱动 {@code ShriekmawModel} 60fps 平滑变形——左键断面蛇腹鞭刃伸展、
 *       短按右键 6 肋向后反折抱臂成骸骨重炮、长按右键 6 肋展开成六角镇魂盾（含尖锥冲撞态）。</li>
 * </ul>
 */
public final class ShriekmawItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation ICON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw.png");
    private static final ResourceLocation TEX_3D =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d.png");
    private static final ResourceLocation GLOW_3D =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d_glow.png");
    private static final ResourceLocation HEX_SHIELD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriekmaw_hex_shield.png");

    private static final int FULL_LIGHT = 0xF000F0;

    private static ShriekmawItemRenderer instance;
    private ShriekmawModel model;

    private ShriekmawItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                Minecraft.getInstance().getEntityModels());
    }

    public static ShriekmawItemRenderer getInstance() {
        if (instance == null) {
            instance = new ShriekmawItemRenderer();
        }
        return instance;
    }

    private ShriekmawModel ensureModel() {
        if (this.model == null) {
            this.model = new ShriekmawModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(ShriekmawModel.LAYER_LOCATION));
        }
        return this.model;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (ctx == ItemDisplayContext.GUI) {
            renderGuiIcon(stack, poseStack, buffer, packedOverlay);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getFrameTime();
        float ageTicks = (mc.level != null ? mc.level.getGameTime() : 0L) + partialTick;

        CompoundTag tag = stack.getTag();
        boolean nbtCharged = tag != null && tag.getBoolean("shriekmaw_charged");
        int nbtMode = tag != null ? tag.getInt("shriekmaw_mode") : ShriekPhase3Visuals.WEAPON_STATE_IDLE;

        // 从本地玩家与动作追踪器获取 60fps 连续变形权重
        float whipT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_WHIP ? 0.85F : 0.0F;
        float cannonT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_CANNON ? 1.0F : 0.0F;
        float shieldT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_SHIELD ? 1.0F : 0.0F;
        float bashT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_BASH ? 1.0F : 0.0F;
        float recoilT = 0.0F;
        boolean charged = nbtCharged;

        Player holder = findLikelyHolder(mc, stack);
        if (holder != null && (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            ShriekPhase3FX.WeaponAnimSnapshot snap = ShriekPhase3FX.sampleWeaponAnim(holder, stack, partialTick);
            whipT = Math.max(whipT, snap.whipT);
            cannonT = Math.max(cannonT, snap.cannonT);
            shieldT = Math.max(shieldT, snap.shieldT);
            bashT = Math.max(bashT, snap.bashT);
            recoilT = snap.recoilT;
            charged = charged || snap.parryCharged;
        }
        if (bashT > 0.01F) {
            shieldT = Math.max(shieldT, 1.0F);
        }

        ShriekmawModel m = ensureModel();
        m.applyMorphPose(whipT, cannonT, shieldT, bashT, charged, ageTicks);

        poseStack.pushPose();
        // 居中对齐 [0..1] 物品空间并翻转 Y 轴对齐模型坐标系
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));

        if (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            // 常态略微上扬指前；进入臂炮时滑向后方紧贴前臂并放平；举盾时向胸前微收
            float pitchDeg = Mth.lerp(cannonT, 32.0F, 0.0F) * (1.0F - shieldT * 0.85F);
            float armSlipZ = 0.34F * cannonT + 0.14F * recoilT - 0.12F * shieldT;
            float guardShiftX = (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND ? -0.18F : 0.0F) * shieldT;
            poseStack.translate(guardShiftX, -0.04F * cannonT, armSlipZ);
            poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            if (whipT > 0.05F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-24.0F * whipT));
            }
        }

        // 主体渲染
        VertexConsumer mainVc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX_3D));
        m.renderToBuffer(poseStack, mainVc, packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F);

        // 发光眼/魂筋/锯齿电脉渲染层（反噬充能态炽紫增强）
        VertexConsumer glowVc = buffer.getBuffer(RenderType.eyes(GLOW_3D));
        float gr = charged ? 1.00F : 0.88F;
        float gg = charged ? 0.72F : 0.96F;
        float gb = 1.00F;
        m.renderToBuffer(poseStack, glowVc, FULL_LIGHT, OverlayTexture.NO_OVERLAY, gr, gg, gb, 1.0F);

        // 长按右键举盾 / 冲撞：在护盾前方展开六角镇魂魂盾膜（可凸成冲撞尖锥）
        if (shieldT > 0.08F) {
            renderHexShieldFilm(poseStack, buffer, shieldT, bashT, charged, ageTicks);
        }

        poseStack.popPose();
    }

    private static void renderGuiIcon(ItemStack stack, PoseStack poseStack,
                                      MultiBufferSource buffer, int packedOverlay) {
        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(ICON_TEX));
        vc.vertex(mat, 0.0F, 0.0F, 0.50F).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, 0.0F, 0.50F).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, 1.0F, 0.50F).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 0.0F, 1.0F, 0.50F).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();

        CompoundTag tag = stack.getTag();
        if (tag != null && tag.getBoolean("shriekmaw_charged")) {
            VertexConsumer aura = buffer.getBuffer(ShriekPhase3FX.getLightningTexType(ICON_TEX));
            aura.vertex(mat, -0.04F, -0.04F, 0.52F).color(210, 128, 255, 130).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.04F, -0.04F, 0.52F).color(210, 128, 255, 130).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.04F, 1.04F, 0.52F).color(92, 240, 255, 130).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, -0.04F, 1.04F, 0.52F).color(92, 240, 255, 130).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        }
        poseStack.popPose();
    }

    private static void renderHexShieldFilm(PoseStack poseStack, MultiBufferSource buffer,
                                            float shieldT, float bashT, boolean charged, float ageTicks) {
        poseStack.pushPose();
        // 位于护手前方 -Z 面
        poseStack.translate(0.0F, 0.0F, -0.34F - bashT * 0.14F);
        float halfSize = 0.62F * shieldT * (1.0F + 0.04F * Mth.sin(ageTicks * 0.24F));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        int r = charged ? 212 : 96;
        int g = charged ? 148 : 238;
        int b = 255;
        int a = Mth.clamp(Math.round(210.0F * shieldT), 0, 255);

        VertexConsumer vc = buffer.getBuffer(ShriekPhase3FX.getLightningTexType(HEX_SHIELD_TEX));
        vc.vertex(mat, -halfSize, -halfSize, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, -halfSize, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, halfSize, 0.0F).color(r, g, b, a).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -halfSize, halfSize, 0.0F).color(r, g, b, a).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();

        // 若处于举盾冲撞态，额外前凸绘制六边形尖锥射线棱
        if (bashT > 0.05F) {
            VertexConsumer coneVc = buffer.getBuffer(ShriekPhase3FX.getPureLightningType());
            float tipZ = -0.36F * bashT;
            int ca = Mth.clamp(Math.round(180.0F * bashT), 0, 255);
            for (int i = 0; i < 6; i++) {
                float ang0 = (i / 6.0F) * ((float) Math.PI * 2.0F);
                float ang1 = ((i + 1) / 6.0F) * ((float) Math.PI * 2.0F);
                float x0 = Mth.cos(ang0) * halfSize * 0.85F, y0 = Mth.sin(ang0) * halfSize * 0.85F;
                float x1 = Mth.cos(ang1) * halfSize * 0.85F, y1 = Mth.sin(ang1) * halfSize * 0.85F;
                coneVc.vertex(mat, x0, y0, 0.0F).color(92, 240, 255, ca / 2).endVertex();
                coneVc.vertex(mat, x1, y1, 0.0F).color(196, 112, 255, ca / 2).endVertex();
                coneVc.vertex(mat, 0.0F, 0.0F, tipZ).color(224, 252, 255, ca).endVertex();
                coneVc.vertex(mat, 0.0F, 0.0F, tipZ).color(224, 252, 255, ca).endVertex();
            }
        }
        poseStack.popPose();
    }

    private static Player findLikelyHolder(Minecraft mc, ItemStack stack) {
        if (mc.player != null && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack)) {
            return mc.player;
        }
        if (mc.level != null) {
            for (Player p : mc.level.players()) {
                if (p.getMainHandItem() == stack || p.getOffhandItem() == stack) {
                    return p;
                }
            }
        }
        return mc.player;
    }
}
