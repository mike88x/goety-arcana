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

/**
 * 《万法织律长袍》纯 Curios body 饰品 3D 渲染器（不占胸甲槽，不遮挡头盔）。
 * <ul>
 *   <li>加宽双层阶梯古金甲片护肩 + 仪式高立领前襟 + 纵向金绣（entityTranslucent）；</li>
 *   <li>多层分叉飘逸后长摆（随移动速度自然向后扬起，避免与护腿穿模）；</li>
 *   <li>万法同款胸前星核微芒 + 背部悬浮双层旋转星环（平时锁定古金与星白，施法动态点亮对应派系色彩）。</li>
 * </ul>
 */
public class OmniforgeRobeCurioRenderer implements ICurioRenderer {

    private static final ResourceLocation ROBE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_curio.png");
    private static final ResourceLocation MANTLE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_mantle.png");
    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_robe_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 连续角速度积分表：[lastAge, outerDeg, innerDeg]，避免施法短暂加速时跳帧
    private static final java.util.Map<Integer, float[]> HALO_SPIN = new java.util.HashMap<>();

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack, SlotContext slotContext, PoseStack pose,
            RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light,
            float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {

        LivingEntity entity = slotContext.entity();
        if (!(parent.getModel() instanceof HumanoidModel<?> humanoid)) return;

        boolean hasChestArmor = !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        float bodyPad = hasChestArmor ? 0.048F : 0.008F;

        pose.pushPose();
        ICurioRenderer.translateIfSneaking(pose, entity);

        // 1. 仪式前襟、立领与加宽双层古金护肩
        drawRobeBodyAndShoulders(pose, buffers, humanoid, bodyPad, light);

        // 2. 多层分叉后长摆（跟随身体，随奔跑自然向后扬起）
        drawRobeMantle(pose, buffers, humanoid, bodyPad, limbSwing, limbSwingAmount, ageInTicks, light);

        // 3. 背部万法同款悬浮星环 + 胸前自发光菱形星核（平时缓慢反向旋转，施法短暂平滑加速并切派系色）
        boolean casting = isSchoolActive(entity);
        float boost = resolveSpinBoost(entity);
        float[] angles = stepHaloAngles(entity.getId(), ageInTicks, boost);
        float[] haloRgb = resolveActiveSchoolRgb(entity);
        drawBackHaloAndCore(pose, buffers, humanoid, bodyPad, ageInTicks, casting, angles[0], angles[1], haloRgb);

        pose.popPose();
    }

    /** 施法瞬间或聚晶蓄力时产生短暂平滑加速系数（1.0 -> 2.8）。 */
    private static float resolveSpinBoost(LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        int charge = tag.getInt("goetyarcana.edict_charge");
        if (charge > 0) {
            return 1.0F + 1.8F * Mth.clamp(charge / 40.0F, 0.25F, 1.0F);
        }
        long remain = tag.getLong("goetyarcana.last_spell_until") - entity.level().getGameTime();
        if (remain <= 0L) return 1.0F;
        // 施法触发后前 40t（remain 100..60）达到加速峰值，随后丝滑回落到缓慢常态
        float pulse = remain > 60L ? 1.0F : Mth.clamp(remain / 60.0F, 0.0F, 1.0F);
        return 1.0F + 1.8F * pulse * pulse;
    }

    private static float[] stepHaloAngles(int entityId, float ageInTicks, float boost) {
        if (HALO_SPIN.size() > 64) {
            HALO_SPIN.clear();
        }
        float[] st = HALO_SPIN.get(entityId);
        if (st == null || ageInTicks < st[0] - 5.0F) {
            st = new float[]{ageInTicks, (ageInTicks * 0.36F) % 360.0F, (-ageInTicks * 0.56F) % 360.0F};
            HALO_SPIN.put(entityId, st);
            return new float[]{st[1], st[2]};
        }
        float dt = Mth.clamp(ageInTicks - st[0], 0.0F, 4.0F);
        st[0] = ageInTicks;
        // 平时外环缓慢顺时针 +0.36°/tick、内环缓慢逆时针 -0.56°/tick；施法短暂平滑加速至 2.8x
        st[1] = (st[1] + dt * 0.36F * boost) % 360.0F;
        st[2] = (st[2] - dt * 0.56F * boost) % 360.0F;
        return new float[]{st[1], st[2]};
    }

    private static boolean isSchoolActive(LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        if (tag.getInt("goetyarcana.edict_charge") > 0) return true;
        long until = tag.getLong("goetyarcana.last_spell_until");
        return until > entity.level().getGameTime();
    }

    private static float[] resolveActiveSchoolRgb(LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        if (tag.getInt("goetyarcana.edict_charge") > 0) {
            // 聚晶蓄力中：炽白与古金辉光
            return new float[]{1.0F, 0.90F, 0.56F};
        }
        long until = tag.getLong("goetyarcana.last_spell_until");
        if (until > entity.level().getGameTime()) {
            int idx = tag.getInt("goetyarcana.last_spell_type");
            if (idx >= 0 && idx < OmniforgeLootVisualsFX.SCHOOL_RGB.length) {
                return OmniforgeLootVisualsFX.SCHOOL_RGB[idx];
            }
        }
        int echoMask = tag.getInt("goetyarcana.robe_echo_mask") & 0x7FF;
        if (echoMask != 0) {
            for (int i = 10; i >= 0; i--) {
                if ((echoMask & (1 << i)) != 0) {
                    return OmniforgeLootVisualsFX.SCHOOL_RGB[i];
                }
            }
        }
        // 平时严格维持古金/星白主色调
        return new float[]{0.94F, 0.80F, 0.46F};
    }

    private static void drawRobeBodyAndShoulders(PoseStack pose, MultiBufferSource buffers,
                                                 HumanoidModel<?> humanoid, float bodyPad, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ROBE_TEX));

        // 胸前仪式前襟与高领（绑定 body）
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);
        Matrix4f bm = pose.last().pose();
        Matrix3f bn = pose.last().normal();
        float zFront = -0.145F - bodyPad;
        emitTexturedQuad(vc, bm, bn, -0.26F, 0.01F, zFront, 0.26F, 0.72F, 0.0F, 0.0F, 0.5F, 0.5F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        // 胸前分叉前裙摆（两片微向外垂展）
        emitTexturedQuad(vc, bm, bn, -0.28F, 0.70F, zFront - 0.015F, 0.02F, 1.24F, 0.0F, 0.5F, 0.25F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitTexturedQuad(vc, bm, bn, -0.02F, 0.70F, zFront - 0.015F, 0.28F, 1.24F, 0.25F, 0.5F, 0.5F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        // 胸口星核暗金底座
        emitTexturedQuad(vc, bm, bn, -0.12F, 0.14F, zFront - 0.018F, 0.12F, 0.38F, 0.5F, 0.5F, 1.0F, 1.0F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();

        // 加宽双层阶梯古金护肩（分别绑定左右臂，动作自然随挥手）
        drawShoulderPauldron(pose, vc, humanoid.rightArm, -1.0F, bodyPad, light);
        drawShoulderPauldron(pose, vc, humanoid.leftArm, 1.0F, bodyPad, light);
    }

    private static void drawShoulderPauldron(PoseStack pose, VertexConsumer vc,
                                             net.minecraft.client.model.geom.ModelPart arm,
                                             float side, float bodyPad, int light) {
        pose.pushPose();
        arm.translateAndRotate(pose);
        // 略收贴双肩，配合 4x4 大块像素纹理，告别突兀厚重方块
        pose.translate(side * (0.12F + bodyPad * 0.5F), -0.135F, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(side * -12.0F));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float hw = 0.20F;
        float hd = 0.195F + bodyPad * 0.45F;
        // 顶面厚实古金肩刃
        emitBoxTop(vc, m, n, -hw, 0.02F, -hd, hw, hd, 0.5F, 0.0F, 1.0F, 0.18F, light);
        // 前后面叠压护甲
        emitTexturedQuad(vc, m, n, -hw, 0.02F, -hd, hw, 0.31F, 0.5F, 0.0F, 1.0F, 0.5F, -1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitTexturedQuad(vc, m, n, -hw, 0.02F, hd, hw, 0.31F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, light, 0.92F, 0.92F, 0.96F, 1.0F);
        // 外侧面甲片
        emitSideQuad(vc, m, n, side * hw, 0.02F, -hd, 0.31F, hd, 0.5F, 0.0F, 1.0F, 0.5F, side, light);
        pose.popPose();
    }

    private static void drawRobeMantle(PoseStack pose, MultiBufferSource buffers,
                                       HumanoidModel<?> humanoid, float bodyPad,
                                       float limbSwing, float limbSwingAmount, float ageInTicks, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(MANTLE_TEX));
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);
        pose.translate(0.0D, 0.02D, 0.165D + bodyPad);
        // Keep the swinging mantle clear of the expanded halo, including its innermost layer.
        float sway = 8.0F + Mth.clamp(limbSwingAmount, 0.0F, 1.0F) * 6.0F + Mth.sin(ageInTicks * 0.08F) * 2.8F;
        pose.mulPose(Axis.XP.rotationDegrees(sway));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        // 双面绘制多层分叉仪式后披风
        emitTexturedQuad(vc, m, n, -0.44F, 0.0F, 0.0F, 0.44F, 1.32F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, light, 1.0F, 1.0F, 1.0F, 1.0F);
        emitTexturedQuad(vc, m, n, -0.44F, 0.0F, 0.008F, 0.44F, 1.32F, 0.0F, 0.0F, 1.0F, 1.0F, -1.0F, light, 0.85F, 0.85F, 0.90F, 1.0F);
        pose.popPose();
    }

    private static void drawBackHaloAndCore(PoseStack pose, MultiBufferSource buffers,
                                            HumanoidModel<?> humanoid, float bodyPad,
                                            float ageInTicks, boolean casting,
                                            float outerDeg, float innerDeg, float[] schoolRgb) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO_TEX));
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);

        // 1. 胸口简化粗实星核自发光（采样 128x128 Tile (0,1): 0.0..0.5, 0.5..1.0，与虚空套像素尺度严丝合缝）
        float corePulse = 0.56F + 0.28F * Mth.sin(ageInTicks * 0.11F);
        float cr = casting ? Mth.lerp(0.55F, 1.0F, schoolRgb[0]) : 0.96F;
        float cg = casting ? Mth.lerp(0.55F, 1.0F, schoolRgb[1]) : 0.96F;
        float cb = casting ? Mth.lerp(0.55F, 1.0F, schoolRgb[2]) : 1.00F;
        Matrix4f cm = pose.last().pose();
        Matrix3f cn = pose.last().normal();
        float zCore = -0.172F - bodyPad;
        emitTexturedQuad(vc, cm, cn, -0.12F, 0.14F, zCore, 0.12F, 0.38F, 0.0F, 0.5F, 0.5F, 1.0F, -1.0F, FULL_BRIGHT, cr, cg, cb, corePulse);

        // 2. 背部高阶神圣律法投影三层光轮（外哥特主环 + 内八芒星轨 + 外围漂浮星棱，单 buffer 合批）
        float zHalo = 0.56F + bodyPad;
        float haloAlpha = casting ? 0.94F : 0.78F;

        // 层 A：外神圣律法主环（Tile (0,0)，缓慢顺时针旋转；平时古金，施法切换派系色）
        pose.pushPose();
        pose.translate(0.0D, -0.04D, zHalo);
        pose.mulPose(Axis.ZP.rotationDegrees(outerDeg));
        Matrix4f hm1 = pose.last().pose();
        Matrix3f hn1 = pose.last().normal();
        float r1 = casting ? schoolRgb[0] : 0.96F;
        float g1 = casting ? schoolRgb[1] : 0.78F;
        float b1 = casting ? schoolRgb[2] : 0.42F;
        emitTexturedQuad(vc, hm1, hn1, -0.64F, -0.64F, 0.0F, 0.64F, 0.64F, 0.0F, 0.0F, 0.5F, 0.5F, 1.0F, FULL_BRIGHT, r1, g1, b1, haloAlpha);
        emitTexturedQuad(vc, hm1, hn1, -0.64F, -0.64F, 0.0F, 0.64F, 0.64F, 0.0F, 0.0F, 0.5F, 0.5F, -1.0F, FULL_BRIGHT, r1, g1, b1, haloAlpha);
        pose.popPose();

        // 层 B：内旋转八芒星轨几何法阵（Tile (1,0)，独立造型，缓慢逆时针反向旋转；平时清冷星白）
        pose.pushPose();
        pose.translate(0.0D, -0.04D, zHalo + 0.045D);
        pose.mulPose(Axis.ZP.rotationDegrees(innerDeg));
        Matrix4f hm2 = pose.last().pose();
        Matrix3f hn2 = pose.last().normal();
        float r2 = casting ? Mth.lerp(0.45F, 1.0F, schoolRgb[0]) : 0.90F;
        float g2 = casting ? Mth.lerp(0.45F, 1.0F, schoolRgb[1]) : 0.94F;
        float b2 = casting ? Mth.lerp(0.45F, 1.0F, schoolRgb[2]) : 1.00F;
        emitTexturedQuad(vc, hm2, hn2, -0.44F, -0.44F, 0.0F, 0.44F, 0.44F, 0.5F, 0.0F, 1.0F, 0.5F, 1.0F, FULL_BRIGHT, r2, g2, b2, haloAlpha * 0.92F);
        emitTexturedQuad(vc, hm2, hn2, -0.44F, -0.44F, 0.0F, 0.44F, 0.44F, 0.5F, 0.0F, 1.0F, 0.5F, -1.0F, FULL_BRIGHT, r2, g2, b2, haloAlpha * 0.92F);
        pose.popPose();

        // 层 C：外围漂浮星棱光曜（Tile (1,1)，超慢漂浮微闪，施法略微外扩）
        float shardS = casting ? 0.78F : 0.72F;
        float shardAlpha = (casting ? 0.88F : 0.52F) * (0.78F + 0.22F * Mth.sin(ageInTicks * 0.09F));
        pose.pushPose();
        pose.translate(0.0D, -0.04D, zHalo - 0.025D);
        pose.mulPose(Axis.ZP.rotationDegrees(outerDeg * 0.55F));
        Matrix4f hm3 = pose.last().pose();
        Matrix3f hn3 = pose.last().normal();
        emitTexturedQuad(vc, hm3, hn3, -shardS, -shardS, 0.0F, shardS, shardS, 0.5F, 0.5F, 1.0F, 1.0F, 1.0F, FULL_BRIGHT, r2, g2, b2, shardAlpha);
        emitTexturedQuad(vc, hm3, hn3, -shardS, -shardS, 0.0F, shardS, shardS, 0.5F, 0.5F, 1.0F, 1.0F, -1.0F, FULL_BRIGHT, r2, g2, b2, shardAlpha);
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

    private static void emitTexturedQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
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
