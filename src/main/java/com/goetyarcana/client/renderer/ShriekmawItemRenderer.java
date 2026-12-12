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
 * 独特异形武器「骸啸裂颚（Shriekmaw）」原版 BEWLR 动态活体 3D 渲染器（V3 形态联动版）。
 * <ul>
 *   <li>GUI 物品栏/快捷栏：实时随当前武器形态（常态骨刃 / 断面鞭刃 / 套臂重炮 / 六角魂盾）切换 16x16 高精图标，反噬充能态叠画紫青脉动光晕；</li>
 *   <li>第一/第三人称手持：实时驱动 {@code ShriekmawModel} 60fps 平滑变形，含 2 段交替斜抽甩鞭、套臂重炮后坐力、居中顶盾冲刺姿势。</li>
 * </ul>
 */
public final class ShriekmawItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation ICON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw.png");
    private static final ResourceLocation ICON_WHIP_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_whip.png");
    private static final ResourceLocation ICON_CANNON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_cannon.png");
    private static final ResourceLocation ICON_SHIELD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_shield.png");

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
        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getFrameTime();
        float ageTicks = (mc.level != null ? mc.level.getGameTime() : 0L) + partialTick;

        if (ctx == ItemDisplayContext.GUI) {
            renderGuiIcon(mc, stack, poseStack, buffer, packedOverlay, partialTick, ageTicks);
            return;
        }

        CompoundTag tag = stack.getTag();
        boolean nbtCharged = tag != null && tag.getBoolean("shriekmaw_charged");
        int nbtMode = tag != null ? tag.getInt("shriekmaw_mode") : ShriekPhase3Visuals.WEAPON_STATE_IDLE;

        float whipT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_WHIP ? 0.85F : 0.0F;
        float whipPhase = whipT;
        int whipCombo = 1;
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
            whipPhase = snap.whipPhase;
            whipCombo = snap.whipCombo;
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
        m.applyMorphPose(whipT, whipPhase, whipCombo, cannonT, shieldT, bashT, charged, ageTicks);

        poseStack.pushPose();
        // 居中对齐 [0..1] 物品空间并翻转 Y 轴对齐模型坐标系
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));

        if (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            boolean isFirstRight = (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            boolean isFirst = ctx.firstPerson();

            // 1. 常态位置微前伸露刃 + 臂炮向后套臂 + 举盾向胸前居中 + 盾冲狠狠往前中路顶出
            float idleFwdZ = isFirst ? -0.10F : 0.0F;
            float idleLiftY = isFirst ? 0.04F : 0.0F;
            float pitchDeg = Mth.lerp(cannonT, 28.0F, 0.0F) * (1.0F - shieldT * 0.88F) - bashT * 10.0F;
            float armSlipZ = idleFwdZ + 0.36F * cannonT + 0.14F * recoilT - 0.14F * shieldT - 0.24F * bashT;
            float guardShiftX = (isFirstRight ? (-0.24F * shieldT - 0.16F * bashT) : (isFirst ? 0.24F * shieldT + 0.16F * bashT : 0.0F));
            float guardShiftY = idleLiftY - 0.04F * cannonT - 0.06F * shieldT + 0.05F * bashT;

            // 2. 2 段交替甩鞭第一人称大弧度斜抽（0..0.24 侧后蓄势 -> 0.24..0.64 跨屏斜抽 -> 0.64..1.0 回正）
            float whipShiftX = 0.0F;
            float whipShiftY = 0.0F;
            float whipShiftZ = 0.0F;
            float whipYaw = 0.0F;
            float whipPitch = 0.0F;
            float whipRoll = 0.0F;
            if (whipT > 0.01F) {
                float p = Mth.clamp(whipPhase > 0.001F ? whipPhase : whipT, 0.0F, 1.0F);
                float dir = whipCombo >= 0 ? 1.0F : -1.0F;
                float swing;
                if (p < 0.24F) {
                    float t = p / 0.24F;
                    swing = -0.35F * Mth.sin(t * ((float) Math.PI * 0.5F));
                } else if (p < 0.64F) {
                    float t = (p - 0.24F) / 0.40F;
                    swing = Mth.lerp(1.0F - (1.0F - t) * (1.0F - t), -0.35F, 1.05F);
                } else {
                    float t = (p - 0.64F) / 0.36F;
                    swing = Mth.lerp(t * t, 1.05F, 0.0F);
                }
                whipShiftX = -0.26F * swing * dir * whipT;
                whipShiftY = (0.12F - 0.20F * swing) * dir * whipT;
                whipShiftZ = -0.18F * Math.abs(swing) * whipT;
                whipYaw = 38.0F * swing * dir * whipT;
                whipPitch = -24.0F * Math.max(0.0F, swing) * whipT;
                whipRoll = (-32.0F - 18.0F * swing) * dir * whipT;
            }

            poseStack.translate(guardShiftX + whipShiftX, guardShiftY + whipShiftY, armSlipZ + whipShiftZ);
            poseStack.mulPose(Axis.YP.rotationDegrees(whipYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg + whipPitch));
            if (Math.abs(whipRoll) > 0.01F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(whipRoll));
            }
            if (shieldT > 0.05F && isFirst) {
                // 举盾和冲撞时盾面微微内收正对前方
                poseStack.mulPose(Axis.YP.rotationDegrees(isFirstRight ? 10.0F * shieldT : -10.0F * shieldT));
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

    private static void renderGuiIcon(Minecraft mc, ItemStack stack, PoseStack poseStack,
                                      MultiBufferSource buffer, int packedOverlay,
                                      float partialTick, float ageTicks) {
        CompoundTag tag = stack.getTag();
        boolean charged = tag != null && tag.getBoolean("shriekmaw_charged");
        int nbtMode = tag != null ? tag.getInt("shriekmaw_mode") : ShriekPhase3Visuals.WEAPON_STATE_IDLE;

        float whipT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_WHIP ? 1.0F : 0.0F;
        float cannonT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_CANNON ? 1.0F : 0.0F;
        float shieldT = (nbtMode == ShriekPhase3Visuals.WEAPON_STATE_SHIELD
                || nbtMode == ShriekPhase3Visuals.WEAPON_STATE_BASH) ? 1.0F : 0.0F;
        float bashT = nbtMode == ShriekPhase3Visuals.WEAPON_STATE_BASH ? 1.0F : 0.0F;

        if (mc.player != null && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack)) {
            ShriekPhase3FX.WeaponAnimSnapshot snap = ShriekPhase3FX.sampleWeaponAnim(mc.player, stack, partialTick);
            whipT = Math.max(whipT, snap.whipT);
            cannonT = Math.max(cannonT, snap.cannonT);
            shieldT = Math.max(shieldT, snap.shieldT);
            bashT = Math.max(bashT, snap.bashT);
            charged = charged || snap.parryCharged;
        }

        ResourceLocation activeIcon = ICON_TEX;
        if (shieldT > 0.25F || bashT > 0.10F) {
            activeIcon = ICON_SHIELD_TEX;
        } else if (cannonT > 0.25F) {
            activeIcon = ICON_CANNON_TEX;
        } else if (whipT > 0.18F) {
            activeIcon = ICON_WHIP_TEX;
        }

        poseStack.pushPose();
        if (bashT > 0.05F) {
            float popScale = 1.0F + 0.10F * bashT;
            poseStack.translate(0.5F, 0.5F, 0.0F);
            poseStack.scale(popScale, popScale, 1.0F);
            poseStack.translate(-0.5F, -0.5F, 0.0F);
        }

        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(activeIcon));
        vc.vertex(mat, 0.0F, 0.0F, 0.50F).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, 0.0F, 0.50F).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 1.0F, 1.0F, 0.50F).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, 0.0F, 1.0F, 0.50F).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                .overlayCoords(packedOverlay).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();

        if (charged) {
            int auraA = Mth.clamp(Math.round(115.0F + 55.0F * Mth.sin(ageTicks * 0.25F)), 60, 180);
            VertexConsumer aura = buffer.getBuffer(ShriekPhase3FX.getLightningTexType(activeIcon));
            aura.vertex(mat, -0.05F, -0.05F, 0.52F).color(210, 128, 255, auraA).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.05F, -0.05F, 0.52F).color(210, 128, 255, auraA).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.05F, 1.05F, 0.52F).color(92, 240, 255, auraA).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, -0.05F, 1.05F, 0.52F).color(92, 240, 255, auraA).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        }
        poseStack.popPose();
    }

    private static void renderHexShieldFilm(PoseStack poseStack, MultiBufferSource buffer,
                                            float shieldT, float bashT, boolean charged, float ageTicks) {
        poseStack.pushPose();
        // 位于护手前方 -Z 面
        poseStack.translate(0.0F, 0.0F, -0.34F - bashT * 0.16F);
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
            float tipZ = -0.42F * bashT;
            int ca = Mth.clamp(Math.round(195.0F * bashT), 0, 255);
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
