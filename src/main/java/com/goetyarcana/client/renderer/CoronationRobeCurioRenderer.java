package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import java.util.HashMap;
import java.util.Map;

/**
 * V5.3 《万律加冕法袍》纯 Curios body 饰品 3D 渲染器（零 Mixin、零硬编译依赖）。
 * <ul>
 *   <li>大块像素密度融合虚空套：加冕双层古金护肩 + 绯红里衬前襟与宽腰带 + 三叉帝王后摆；</li>
 *   <li>胸口绯红星心双峰心跳脉动（呼应「袍下那颗凡心，仍在跳动」）；</li>
 *   <li>背部古金加冕外冠环 + 绯红十一律法内星轮连续角速度积分逆向旋转（施法无敌 3.0x 加速）。</li>
 * </ul>
 */
public class CoronationRobeCurioRenderer implements ICurioRenderer {

    private static final ResourceLocation ROBE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/coronation_robe_curio.png");
    private static final ResourceLocation MANTLE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/coronation_robe_mantle.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/coronation_robe_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 连续角速度积分表：[lastAge, outerDeg, innerDeg]
    private static final Map<Integer, float[]> SPIN_STATE = new HashMap<>();

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack, SlotContext slotContext, PoseStack pose,
            RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light,
            float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {

        LivingEntity entity = slotContext.entity();
        if (!(parent.getModel() instanceof HumanoidModel<?> humanoid)) return;

        boolean hasChestArmor = !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        float bodyPad = hasChestArmor ? 0.052F : 0.010F;

        pose.pushPose();
        ICurioRenderer.translateIfSneaking(pose, entity);

        // 1. 加冕前襟、绯红里衬与大块像素双层古金护肩
        drawBodyAndPauldrons(pose, buffers, humanoid, bodyPad, light);

        // 2. 帝王三叉分叉后摆
        drawMantle(pose, buffers, humanoid, bodyPad, limbSwingAmount, ageInTicks, light);

        // 3. 心跳绯红星心 + 背部古金×绯红双层加冕星环（单 buffer 合批）
        CompoundTag tag = entity.getPersistentData();
        boolean casting = tag.getInt("goetyarcana.edict_charge") > 0
                || tag.getInt("goetyarcana.final_edict_charge") > 0
                || tag.getBoolean("goetyarcana.coronation_invuln")
                || entity.isUsingItem();
        float boost = casting ? 3.0F : 1.0F;
        float[] angles = stepAngles(entity.getId(), ageInTicks, boost);
        drawCoreAndHalos(pose, buffers, humanoid, bodyPad, ageInTicks, casting, angles[0], angles[1]);

        pose.popPose();
    }

    private static float[] stepAngles(int entityId, float ageInTicks, float boost) {
        if (SPIN_STATE.size() > 64) {
            SPIN_STATE.clear();
        }
        float[] st = SPIN_STATE.get(entityId);
        if (st == null || ageInTicks < st[0] - 5.0F) {
            st = new float[]{ageInTicks, (ageInTicks * 0.42F) % 360.0F, (-ageInTicks * 0.72F) % 360.0F};
            SPIN_STATE.put(entityId, st);
            return new float[]{st[1], st[2]};
        }
        float dt = Mth.clamp(ageInTicks - st[0], 0.0F, 4.0F);
        st[0] = ageInTicks;
        st[1] = (st[1] + dt * 0.42F * boost) % 360.0F;
        st[2] = (st[2] - dt * 0.72F * boost) % 360.0F;
        return new float[]{st[1], st[2]};
    }

    private static float heartbeatPulse(float ageInTicks) {
        float t = (ageInTicks * 0.036F) % 1.0F;
        float b1 = (float) Math.exp(-Math.pow((t - 0.18F) / 0.065F, 2.0D));
        float b2 = 0.65F * (float) Math.exp(-Math.pow((t - 0.34F) / 0.080F, 2.0D));
        return Mth.clamp(b1 + b2, 0.0F, 1.0F);
    }

    private static void drawBodyAndPauldrons(PoseStack pose, MultiBufferSource buffers,
                                             HumanoidModel<?> humanoid, float bodyPad, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ROBE_TEX));

        pose.pushPose();
        humanoid.body.translateAndRotate(pose);
        Matrix4f bm = pose.last().pose();
        Matrix3f bn = pose.last().normal();
        float zFront = -0.148F - bodyPad;
        emitQuad(vc, bm, bn, -0.265F, 0.01F, zFront, 0.265F, 0.73F, 0.0F, 0.0F, 0.5F, 0.5F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitQuad(vc, bm, bn, -0.29F, 0.70F, zFront - 0.016F, 0.02F, 1.26F, 0.0F, 0.5F, 0.25F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitQuad(vc, bm, bn, -0.02F, 0.70F, zFront - 0.016F, 0.29F, 1.26F, 0.25F, 0.5F, 0.5F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitQuad(vc, bm, bn, -0.13F, 0.13F, zFront - 0.020F, 0.13F, 0.39F, 0.5F, 0.5F, 1.0F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();

        drawPauldron(pose, vc, humanoid.rightArm, -1.0F, bodyPad, light);
        drawPauldron(pose, vc, humanoid.leftArm, 1.0F, bodyPad, light);
    }

    private static void drawPauldron(PoseStack pose, VertexConsumer vc,
                                     net.minecraft.client.model.geom.ModelPart arm,
                                     float side, float bodyPad, int light) {
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(side * (0.125F + bodyPad * 0.5F), -0.14F, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(side * -14.0F));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float hw = 0.215F;
        float hd = 0.205F + bodyPad * 0.45F;
        emitBoxTop(vc, m, n, -hw, 0.02F, -hd, hw, hd, 0.5F, 0.0F, 1.0F, 0.18F, light);
        emitQuad(vc, m, n, -hw, 0.02F, -hd, hw, 0.32F, 0.5F, 0.0F, 1.0F, 0.5F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitQuad(vc, m, n, -hw, 0.02F, hd, hw, 0.32F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, light, 0.92F, 0.92F, 0.96F, 1.0F);
        emitSideQuad(vc, m, n, side * hw, 0.02F, -hd, 0.32F, hd, 0.5F, 0.0F, 1.0F, 0.5F, side, light);
        pose.popPose();
    }

    private static void drawMantle(PoseStack pose, MultiBufferSource buffers,
                                   HumanoidModel<?> humanoid, float bodyPad,
                                   float limbSwingAmount, float ageInTicks, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(MANTLE_TEX));
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);
        pose.translate(0.0D, 0.015D, 0.172D + bodyPad);
        // Keep the swinging mantle clear of the expanded halo, including its innermost layer.
        float sway = 8.5F + Mth.clamp(limbSwingAmount, 0.0F, 1.0F) * 6.0F + Mth.sin(ageInTicks * 0.085F) * 3.0F;
        pose.mulPose(Axis.XP.rotationDegrees(sway));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        emitQuad(vc, m, n, -0.46F, 0.0F, 0.0F, 0.46F, 1.36F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitQuad(vc, m, n, -0.46F, 0.0F, 0.008F, 0.46F, 1.36F, 0.0F, 0.0F, 1.0F, 1.0F, -1.0F, light, 0.86F, 0.84F, 0.90F, 1.0F);
        pose.popPose();
    }

    private static void drawCoreAndHalos(PoseStack pose, MultiBufferSource buffers,
                                         HumanoidModel<?> humanoid, float bodyPad,
                                         float ageInTicks, boolean casting,
                                         float outerDeg, float innerDeg) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO_TEX));
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);

        // 1. 胸口双峰心跳绯红星心（Tile (0,1)）
        float hb = heartbeatPulse(ageInTicks);
        float coreAlpha = 0.58F + 0.40F * hb;
        float coreScale = 1.0F + 0.12F * hb;
        pose.pushPose();
        pose.translate(0.0D, 0.26D, -0.178D - bodyPad);
        pose.scale(coreScale, coreScale, 1.0F);
        Matrix4f cm = pose.last().pose();
        Matrix3f cn = pose.last().normal();
        float cr = 1.0F;
        float cg = Mth.lerp(hb, 0.34F, 0.82F);
        float cb = Mth.lerp(hb, 0.42F, 0.86F);
        emitQuad(vc, cm, cn, -0.13F, -0.13F, 0.0F, 0.13F, 0.13F, 0.0F, 0.5F, 0.5F, 1.0F, -1.0F, FULL_BRIGHT, cr, cg, cb, coreAlpha);
        pose.popPose();

        // 2. 背部古金加冕外冠环（Tile (0,0)，顺时针）
        float zHalo = 0.56F + bodyPad;
        float expand = casting ? 1.08F : 1.0F;
        float alpha = casting ? 0.96F : 0.84F;

        pose.pushPose();
        pose.translate(0.0D, -0.04D, zHalo);
        pose.mulPose(Axis.ZP.rotationDegrees(outerDeg));
        pose.scale(expand, expand, 1.0F);
        Matrix4f hm1 = pose.last().pose();
        Matrix3f hn1 = pose.last().normal();
        emitQuad(vc, hm1, hn1, -0.70F, -0.70F, 0.0F, 0.70F, 0.70F, 0.0F, 0.0F, 0.5F, 0.5F, 1.0F, FULL_BRIGHT, 0.98F, 0.82F, 0.46F, alpha);
        emitQuad(vc, hm1, hn1, -0.70F, -0.70F, 0.0F, 0.70F, 0.70F, 0.0F, 0.0F, 0.5F, 0.5F, -1.0F, FULL_BRIGHT, 0.98F, 0.82F, 0.46F, alpha);
        pose.popPose();

        // 3. 内逆转十一律法绯红星轮（Tile (1,0)，逆时针）
        pose.pushPose();
        pose.translate(0.0D, -0.04D, zHalo + 0.05D);
        pose.mulPose(Axis.ZP.rotationDegrees(innerDeg));
        pose.scale(expand, expand, 1.0F);
        Matrix4f hm2 = pose.last().pose();
        Matrix3f hn2 = pose.last().normal();
        emitQuad(vc, hm2, hn2, -0.49F, -0.49F, 0.0F, 0.49F, 0.49F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, FULL_BRIGHT, 0.98F, 0.36F, 0.48F, alpha * 0.94F);
        emitQuad(vc, hm2, hn2, -0.49F, -0.49F, 0.0F, 0.49F, 0.49F, 0.5F, 0.0F, 1.0F, 0.5F, -1.0F, FULL_BRIGHT, 0.98F, 0.36F, 0.48F, alpha * 0.94F);
        pose.popPose();

        pose.popPose();
    }

    private static void emitBoxTop(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                   float x0, float y, float z0, float x1, float z1,
                                   float u0, float v0, float u1, float v1, int light) {
        vtx(vc, m, n, x0, y, z0, u0, v0, 0, -1, 0, light, 1.0F, 1.0F, 1.0F, 1.0F);
        vtx(vc, m, n, x1, y, z0, u1, v0, 0, -1, 0, light, 1.0F, 1.0F, 1.0F, 1.0F);
        vtx(vc, m, n, x1, y, z1, u1, v1, 0, -1, 0, light, 1.0F, 1.0F, 1.0F, 1.0F);
        vtx(vc, m, n, x0, y, z1, u0, v1, 0, -1, 0, light, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void emitSideQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                     float x, float y0, float z0, float y1, float z1,
                                     float u0, float v0, float u1, float v1, float nx, int light) {
        vtx(vc, m, n, x, y0, z0, u0, v0, nx, 0, 0, light, 0.94F, 0.94F, 0.98F, 1.0F);
        vtx(vc, m, n, x, y0, z1, u1, v0, nx, 0, 0, light, 0.94F, 0.94F, 0.98F, 1.0F);
        vtx(vc, m, n, x, y1, z1, u1, v1, nx, 0, 0, light, 0.88F, 0.88F, 0.94F, 1.0F);
        vtx(vc, m, n, x, y1, z0, u0, v1, nx, 0, 0, light, 0.88F, 0.88F, 0.94F, 1.0F);
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                 float x0, float y0, float z, float x1, float y1,
                                 float u0, float v0, float u1, float v1, float nz,
                                 int light, float r, float g, float b, float a) {
        if (nz < 0.0F) {
            vtx(vc, m, n, x0, y1, z, u0, v1, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x1, y1, z, u1, v1, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x1, y0, z, u1, v0, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x0, y0, z, u0, v0, 0, 0, nz, light, r, g, b, a);
        } else {
            vtx(vc, m, n, x1, y1, z, u0, v1, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x0, y1, z, u1, v1, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x0, y0, z, u1, v0, 0, 0, nz, light, r, g, b, a);
            vtx(vc, m, n, x1, y0, z, u0, v0, 0, 0, nz, light, r, g, b, a);
        }
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, Matrix3f n,
                            float x, float y, float z, float u, float v,
                            float nx, float ny, float nz, int light,
                            float r, float g, float b, float a) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
