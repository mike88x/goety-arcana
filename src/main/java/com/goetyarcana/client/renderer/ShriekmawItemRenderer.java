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
 * 独特异形武器「骸啸裂颚（Shriekmaw）」原版 BEWLR 动态活体 3D 渲染器（V6 Goety 哥特重铸版）。
 * <ul>
 *   <li>GUI 物品栏/快捷栏：实时随当前武器形态（常态骨刃 / 8 股骨鞭 / 套臂黑铁炮 / 哥特法阵盾）切换 32x32 高清 Goety 图标，反噬充能态叠画暗紫幽青咒环；</li>
 *   <li>第一/第三人称手持：实时驱动 {@code ShriekmawModel} 60fps 变形，并在盾态展开双层反向旋转哥特邪典大法阵结界（第三人称达 ~2.2 格覆盖全身）。</li>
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
            boolean isThirdRight = (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
            boolean isFirst = ctx.firstPerson();

            // 1. 常态位置微前伸露刃 + 臂炮向后套臂 + 第一人称前推居中举盾 / 第三人称高位抬盾护胸口头肩
            float idleFwdZ = isFirst ? -0.10F : 0.0F;
            float idleLiftY = isFirst ? 0.04F : 0.0F;
            float pitchDeg = isFirst
                    ? (Mth.lerp(cannonT, 28.0F, 0.0F) * (1.0F - shieldT * 0.88F) - bashT * 10.0F)
                    : (Mth.lerp(cannonT, 28.0F, 0.0F) * (1.0F - shieldT) - bashT * 6.0F);
            float armSlipZ = idleFwdZ + 0.36F * cannonT + 0.14F * recoilT - 0.22F * shieldT - 0.24F * bashT;
            float guardShiftX = isFirst
                    ? (isFirstRight ? (-0.28F * shieldT - 0.16F * bashT) : (0.28F * shieldT + 0.16F * bashT))
                    : ((isThirdRight ? -0.18F : 0.18F) * shieldT);
            float guardShiftY = isFirst
                    ? (idleLiftY - 0.04F * cannonT - 0.02F * shieldT + 0.05F * bashT)
                    : (idleLiftY - 0.04F * cannonT + 0.28F * shieldT + 0.08F * bashT);

            // 2. V4 高帧克制斜劈手势（全程一阶连续 smoothstep，绝不把剑柄甩翻怼脸）
            float whipShiftX = 0.0F;
            float whipShiftY = 0.0F;
            float whipShiftZ = 0.0F;
            float whipYaw = 0.0F;
            float whipPitch = 0.0F;
            float whipRoll = 0.0F;
            if (whipPhase > 0.001F && whipPhase < 0.999F) {
                float p = whipPhase;
                float dir = whipCombo >= 0 ? 1.0F : -1.0F;
                float thrust;
                if (p < 0.18F) {
                    float u = p / 0.18F;
                    float s = u * u * (3.0F - 2.0F * u);
                    thrust = -0.30F * s;
                } else if (p < 0.50F) {
                    float u = (p - 0.18F) / 0.32F;
                    float s = u * u * (3.0F - 2.0F * u);
                    thrust = Mth.lerp(s, -0.30F, 1.00F);
                } else {
                    float u = (p - 0.50F) / 0.50F;
                    float s = u * u * (3.0F - 2.0F * u);
                    thrust = Mth.lerp(s, 1.00F, 0.00F);
                }
                whipShiftX = -0.09F * Math.max(0.0F, thrust) * dir;
                whipShiftY = 0.03F * thrust;
                whipShiftZ = -0.14F * thrust;
                whipYaw = 16.0F * thrust * dir;
                whipPitch = -7.0F * Math.max(0.0F, thrust);
                whipRoll = 14.0F * thrust * dir;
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

        // Goety 克制幽青 / 反噬暗紫魂火发光层
        VertexConsumer glowVc = buffer.getBuffer(RenderType.eyes(GLOW_3D));
        float gr = charged ? 0.94F : 0.76F;
        float gg = charged ? 0.62F : 0.94F;
        float gb = charged ? 1.00F : 0.98F;
        m.renderToBuffer(poseStack, glowVc, FULL_LIGHT, OverlayTexture.NO_OVERLAY, gr, gg, gb, 1.0F);

        // 长按右键举盾 / 冲撞：在护盾前方展开扩容双层反向旋转哥特邪典符文法阵盾
        if (shieldT > 0.08F) {
            renderHexShieldFilm(poseStack, buffer, ctx.firstPerson(), shieldT, bashT, charged, ageTicks);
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
            int auraA = Mth.clamp(Math.round(105.0F + 50.0F * Mth.sin(ageTicks * 0.25F)), 55, 165);
            VertexConsumer aura = buffer.getBuffer(ShriekPhase3FX.getLightningTexType(activeIcon));
            aura.vertex(mat, -0.05F, -0.05F, 0.52F).color(164, 92, 215, auraA).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.05F, -0.05F, 0.52F).color(164, 92, 215, auraA).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, 1.05F, 1.05F, 0.52F).color(68, 198, 224, auraA).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            aura.vertex(mat, -0.05F, 1.05F, 0.52F).color(68, 198, 224, auraA).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        }
        poseStack.popPose();
    }

    private static void renderHexShieldFilm(PoseStack poseStack, MultiBufferSource buffer, boolean isFirst,
                                            float shieldT, float bashT, boolean charged, float ageTicks) {
        poseStack.pushPose();
        // 位于护手前方 -Z 面：标准 Alpha 混合精准还原预览图深邃哥特法阵盾（绝不加色漂白）
        poseStack.translate(0.0F, 0.0F, (isFirst ? -0.44F : -0.36F) - bashT * 0.14F);
        float pulse = 1.0F + 0.03F * Mth.sin(ageTicks * 0.20F);
        float shieldHalf = (isFirst ? 0.86F : 1.18F) * shieldT * pulse;

        int mainR = charged ? 246 : 255;
        int mainG = charged ? 212 : 255;
        int mainB = 255;
        int mainA = Mth.clamp(Math.round((isFirst ? 215.0F : 242.0F) * shieldT), 0, 255);

        // 1. 主哥特邪典符文法阵盘（entityTranslucent 保留深蓝底与锐利古青/暗紫/古铜纹路）
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(HEX_SHIELD_TEX));
        float spin = ageTicks * 0.85F + bashT * 5.0F;
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(spin));
        emitShieldQuad(vc, poseStack.last().pose(), poseStack.last().normal(), shieldHalf, mainR, mainG, mainB, mainA);
        poseStack.popPose();

        // 2. 法阵最外沿极细克制鬼火轮廓环（不遮内部符文，强化夜间立体轮廓）
        VertexConsumer pureVc = buffer.getBuffer(ShriekPhase3FX.getPureLightningType());
        float outerR = shieldHalf * 0.94F;
        float rimW = 0.045F * shieldT;
        int rimR = charged ? 216 : 68;
        int rimG = charged ? 168 : 194;
        int rimB = charged ? 88 : 220;
        int rimA = Mth.clamp(Math.round(160.0F * shieldT), 0, 255);
        Matrix4f rimMat = poseStack.last().pose();
        int segs = 24;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * ((float) Math.PI * 2.0F);
            float a1 = ((i + 1) / (float) segs) * ((float) Math.PI * 2.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float rIn = Math.max(0.05F, outerR - rimW * 0.5F);
            float rOut = outerR + rimW * 0.5F;
            pureVc.vertex(rimMat, c0 * rIn, s0 * rIn, -0.01F).color(rimR, rimG, rimB, rimA).endVertex();
            pureVc.vertex(rimMat, c0 * rOut, s0 * rOut, -0.01F).color(rimR, rimG, rimB, rimA).endVertex();
            pureVc.vertex(rimMat, c1 * rOut, s1 * rOut, -0.01F).color(rimR, rimG, rimB, rimA).endVertex();
            pureVc.vertex(rimMat, c1 * rIn, s1 * rIn, -0.01F).color(rimR, rimG, rimB, rimA).endVertex();
        }

        // 3. 举盾冲撞态：外缘向后（+Z）掠出 8 道短促暗蓝幽青破风气流行线（取代生硬白棱锥）
        if (bashT > 0.05F) {
            int sa = Mth.clamp(Math.round(190.0F * bashT), 0, 255);
            float streakLen = 0.52F * bashT;
            for (int i = 0; i < 8; i++) {
                float ang = (i / 8.0F) * ((float) Math.PI * 2.0F) + ageTicks * 0.08F;
                float ca = Mth.cos(ang), saAng = Mth.sin(ang);
                float tx = -saAng * 0.025F, ty = ca * 0.025F;
                float px = ca * outerR * 0.96F;
                float py = saAng * outerR * 0.96F;
                pureVc.vertex(rimMat, px - tx, py - ty, 0.0F).color(72, 198, 224, sa).endVertex();
                pureVc.vertex(rimMat, px + tx, py + ty, 0.0F).color(72, 198, 224, sa).endVertex();
                pureVc.vertex(rimMat, px * 1.12F + tx * 0.3F, py * 1.12F + ty * 0.3F, streakLen).color(36, 78, 128, 0).endVertex();
                pureVc.vertex(rimMat, px * 1.12F - tx * 0.3F, py * 1.12F - ty * 0.3F, streakLen).color(36, 78, 128, 0).endVertex();
            }
        }
        poseStack.popPose();
    }

    private static void emitShieldQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                       float halfSize, int r, int g, int b, int a) {
        vc.vertex(mat, -halfSize, -halfSize, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, -halfSize, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, halfSize, 0.0F).color(r, g, b, a).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -halfSize, halfSize, 0.0F).color(r, g, b, a).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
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
