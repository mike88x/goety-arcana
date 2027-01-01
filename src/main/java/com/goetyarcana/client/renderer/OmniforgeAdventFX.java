package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.OmniforgeStaffKeyHandler;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * V5.5c 主动技能「万法降临」全 3D 立体纯原生渲染器（零 Mixin · 零黑名单 API）。
 *
 * <p>采用万法织骸同款 MC 棱角 3D 块面网格（PoseStack + VertexConsumer 盒体）：
 * 1. 第三人称：高约 5.5 格的立体星尘万法上半身（皇冠头颅 / 双层宽肩甲 / 自转胸口星核 /
 *    星尘碎带下摆）+ 三重神环 + 双侧黑曜鎏金 3D 巨臂；增效态低头俯首 18°；
 * 2. 第一人称：视野左右边缘双神环弧边（中心准星 100% 净空）+ 齐射反转后坐；
 * 3. 巨臂节制：仅在齐射释放瞬间（0..10 tick ≈ 0.5s）从视野左上方掠过一截立体 3D
 *    暗曜金甲护臂与棱角星渊爪（掌心微环闪烁），绝不使用 2D 纸片糊脸。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeAdventFX {

    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final ResourceLocation HAND_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_hand.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    // 64x64 四象限 UV 映射
    private static final float U0_ARMOR = 0.0F, V0_ARMOR = 0.0F, U1_ARMOR = 0.5F, V1_ARMOR = 0.5F;
    private static final float U0_GOLD  = 0.5F, V0_GOLD  = 0.0F, U1_GOLD  = 1.0F, V1_GOLD  = 0.5F;
    private static final float U0_CLAW  = 0.0F, V0_CLAW  = 0.5F, U1_CLAW  = 0.5F, V1_CLAW  = 1.0F;
    private static final float U0_CORE  = 0.5F, V0_CORE  = 0.5F, U1_CORE  = 1.0F, V1_CORE  = 1.0F;

    private static final Map<Integer, AdventState> ACTIVE = new HashMap<>();

    private static final class AdventState {
        final boolean usurper;
        int schoolMask;
        int age;
        final int maxAge;
        int volleyAge = -1;
        int volleyCount = 0;

        AdventState(boolean usurper, int schoolMask, int maxAge) {
            this.usurper = usurper;
            this.schoolMask = schoolMask;
            this.maxAge = Math.max(40, maxAge);
        }
    }

    private OmniforgeAdventFX() {}

    // 公开静态触发入口（供后端网络包反射或直接调用）
    public static void triggerAdventStart(int entityId, boolean usurper, int schoolMask, int durationTicks) {
        ACTIVE.put(entityId, new AdventState(usurper, schoolMask, durationTicks));
    }

    public static void triggerAdventVolley(int entityId, int firedCount, int schoolMask) {
        AdventState st = ACTIVE.get(entityId);
        if (st == null) {
            st = new AdventState(false, schoolMask, 100);
            ACTIVE.put(entityId, st);
        }
        st.volleyAge = 0;
        st.volleyCount = Math.max(1, firedCount);
        st.schoolMask = schoolMask != 0 ? schoolMask : st.schoolMask;
        var local = Minecraft.getInstance().player;
        if (local != null && local.getId() == entityId) {
            if (st.usurper) UsurperStaffItemRenderer.triggerCastPulse(1.0F);
            else OmniforgeStaffItemRenderer.triggerCastPulse(1.0F);
        }
    }

    public static void triggerAdventEnd(int entityId) {
        ACTIVE.remove(entityId);
    }

    public static boolean isAdventActive(int entityId) {
        return ACTIVE.containsKey(entityId);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Iterator<Map.Entry<Integer, AdventState>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            AdventState st = it.next().getValue();
            st.age++;
            if (st.volleyAge >= 0) {
                st.volleyAge++;
                if (st.volleyAge > 20) st.volleyAge = -1;
            }
            if (st.age >= st.maxAge) {
                it.remove();
            }
        }
    }

    // ==================== 第三人称：身后 5.5 格全 3D 万法神骸巨像 ====================
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();
        float pt = event.getPartialTick();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        for (Map.Entry<Integer, AdventState> e : ACTIVE.entrySet()) {
            Entity ent = mc.level.getEntity(e.getKey());
            if (!(ent instanceof Player pl)) continue;
            if (pl == mc.player && mc.options.getCameraType().isFirstPerson()) continue;

            AdventState st = e.getValue();
            float t = st.age + pt;
            float appear = Mth.clamp(t / 14.0F, 0.0F, 1.0F);
            float fade = Mth.clamp((st.maxAge - t) / 14.0F, 0.0F, 1.0F);
            float alpha = appear * fade;
            if (alpha <= 0.02F) continue;

            double px = Mth.lerp(pt, pl.xo, pl.getX());
            double py = Mth.lerp(pt, pl.yo, pl.getY());
            double pz = Mth.lerp(pt, pl.zo, pl.getZ());
            float yaw = Mth.lerp(pt, pl.yBodyRotO, pl.yBodyRot);

            float recoil = 0.0F;
            float revSpin = 0.0F;
            float handReach = 0.0F;
            if (st.volleyAge >= 0) {
                float vt = st.volleyAge + pt;
                recoil = (float) Math.sin(Mth.clamp(vt / 6.0F, 0.0F, 1.0F) * Math.PI) * 0.45F;
                revSpin = -Mth.clamp(1.0F - vt / 14.0F, 0.0F, 1.0F) * 58.0F;
                handReach = vt <= 10.0F ? (float) Math.sin((vt / 10.0F) * Math.PI) : 0.0F;
            }

            float hover = (float) Math.sin(t * 0.08F) * 0.14F;
            float bowPitch = st.usurper ? 18.0F * appear : 0.0F;
            // 克制高级染色：本体保留暗紫黑曜 + 古金质感，绯红主情绪交给三重外神环
            float rCol = st.usurper ? 1.00F : 0.96F;
            float gCol = st.usurper ? 0.84F : 0.88F;
            float bCol = st.usurper ? 0.88F : 1.00F;
            float haloR = st.usurper ? 1.00F : 0.96F;
            float haloG = st.usurper ? 0.44F : 0.88F;
            float haloB = st.usurper ? 0.56F : 1.00F;

            ps.pushPose();
            ps.translate(px - camPos.x, py - camPos.y + 3.05 + hover, pz - camPos.z);
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            ps.translate(0.0, 0.0, -1.85 - recoil * 0.55);

            // 背后三重反向旋转神环
            VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
            ps.pushPose();
            ps.translate(0.0, 0.72, -0.78 - recoil * 0.35);
            ps.mulPose(Axis.ZP.rotationDegrees(t * 1.4F + revSpin));
            drawQuad(ps, vcHalo, 2.95F + recoil * 0.40F, haloR, haloG, haloB, alpha * 0.88F);
            ps.popPose();

            ps.pushPose();
            ps.translate(0.0, 0.72, -0.66 - recoil * 0.25);
            ps.mulPose(Axis.ZP.rotationDegrees(-t * 2.2F - revSpin * 1.4F));
            drawQuad(ps, vcHalo, 2.08F + recoil * 0.28F, st.usurper ? 1.00F : 0.56F,
                    st.usurper ? 0.28F : 0.90F, st.usurper ? 0.44F : 1.00F, alpha * 0.74F);
            ps.popPose();

            ps.pushPose();
            ps.translate(0.0, 0.72, -0.54 - recoil * 0.16);
            ps.mulPose(Axis.ZP.rotationDegrees(t * 3.1F + revSpin * 1.8F));
            drawQuad(ps, vcHalo, 1.32F + recoil * 0.18F, 1.00F, 0.92F, 0.72F, alpha * 0.62F);
            ps.popPose();

            // Highlight the schools represented in the server-approved queue.
            for (int i = 0; i < 11; i++) {
                if ((st.schoolMask & 1 << i) == 0) continue;
                float[] rgb = OmniforgeRitualFX.SCHOOL_RGB[i];
                ps.pushPose();
                ps.translate(0, .72, -.46);
                ps.mulPose(Axis.ZP.rotationDegrees(t * 1.4F + revSpin + i * (360F / 11)));
                ps.translate(0, 2.62 + recoil * .4, 0);
                drawQuad(ps, vcHalo, .18F + handReach * .1F, rgb[0], rgb[1], rgb[2], alpha);
                ps.popPose();
            }

            // 3D 万法神骸上半身 + 双侧立体巨臂
            VertexConsumer vcArm = buf.getBuffer(RenderType.entityTranslucent(HAND_TEX));
            drawColossusTorso(ps, vcArm, rCol, gCol, bCol, alpha, bowPitch, t);

            for (int side : new int[]{-1, 1}) {
                ps.pushPose();
                ps.translate(side * 1.18, 0.44, 0.08);
                ps.mulPose(Axis.YP.rotationDegrees(side * (16.0F - handReach * 10.0F)));
                ps.mulPose(Axis.ZP.rotationDegrees(side * (14.0F - handReach * 8.0F)));
                drawAdventArm3D(ps, vcArm, buf, side, rCol, gCol, bCol, alpha, handReach, t);
                ps.popPose();
            }

            ps.popPose();
        }
    }

    // ==================== 第一人称：两侧神环弧边 + 仅释放瞬间挥探 3D 巨臂 ====================
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        AdventState st = ACTIVE.get(mc.player.getId());
        if (st == null) return;
        if (OmniforgeStaffKeyHandler.heldOmniforgeStaff(mc.player).isEmpty()) return;

        float pt = event.getPartialTick();
        float t = st.age + pt;
        float appear = Mth.clamp(t / 10.0F, 0.0F, 1.0F);
        float fade = Mth.clamp((st.maxAge - t) / 10.0F, 0.0F, 1.0F);
        float alpha = appear * fade;
        if (alpha <= 0.02F) return;

        // 齐射瞬间：反向旋转冲击 + 向外后坐回弹
        float recoil = 0.0F;
        float revSpin = 0.0F;
        float handFlash = 0.0F;
        if (st.volleyAge >= 0) {
            float vt = st.volleyAge + pt;
            recoil = (float) Math.sin(Mth.clamp(vt / 6.0F, 0.0F, 1.0F) * Math.PI) * 0.18F;
            revSpin = -Mth.clamp(1.0F - vt / 12.0F, 0.0F, 1.0F) * 64.0F;
            // 3D 巨臂仅在 0..10 tick（~0.5s）伸入左上方视野边缘，其余时间完全收起
            if (vt <= 10.0F) {
                handFlash = (float) Math.sin((vt / 10.0F) * Math.PI);
            }
        }

        PoseStack ps = event.getPoseStack();
        MultiBufferSource buf = event.getMultiBufferSource();
        float rCol = st.usurper ? 1.00F : 0.96F;
        float gCol = st.usurper ? 0.84F : 0.88F;
        float bCol = st.usurper ? 0.88F : 1.00F;
        float haloR = st.usurper ? 1.00F : 0.96F;
        float haloG = st.usurper ? 0.44F : 0.88F;
        float haloB = st.usurper ? 0.56F : 1.00F;

        // 两侧边缘神环弧边（中心准星 100% 净空）
        VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
        for (int side : new int[]{-1, 1}) {
            ps.pushPose();
            ps.translate(side * (1.16 + recoil * 0.55), 0.06 - recoil * 0.08, -1.25 - recoil * 0.25);
            ps.mulPose(Axis.ZP.rotationDegrees(side * (t * 1.8F + revSpin)));
            drawQuad(ps, vcHalo, 0.72F + recoil * 0.12F, haloR, haloG, haloB, alpha * 0.62F);
            ps.popPose();
        }

        // 立体 3D 万法左巨臂仅在齐射释放瞬间（handFlash > 0.03）从视野左缘斜向右前方伸出
        if (handFlash > 0.03F) {
            VertexConsumer vcArm = buf.getBuffer(RenderType.entityTranslucent(HAND_TEX));
            ps.pushPose();
            ps.translate(-1.12F + handFlash * 0.08F, 0.44F - handFlash * 0.06F, -0.55F - handFlash * 0.14F);
            ps.mulPose(Axis.YP.rotationDegrees(122.0F - handFlash * 6.0F));
            ps.mulPose(Axis.XP.rotationDegrees(-6.0F + handFlash * 4.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(-10.0F));
            ps.scale(0.58F, 0.58F, 0.58F);
            drawAdventArm3D(ps, vcArm, buf, -1, rCol, gCol, bCol, alpha * handFlash, handFlash, t);
            ps.popPose();
        }
    }

    // ==================== 3D 万法神骸上半身 ====================
    private static void drawColossusTorso(PoseStack ps, VertexConsumer vc,
                                          float r, float g, float b, float alpha,
                                          float bowPitch, float t) {
        // 胸甲主体（暗曜大块面）
        drawBox(ps, vc, -0.68F, -0.62F, -0.34F, 0.68F, 0.72F, 0.34F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.86F);
        // 古金胸肋护片与锁骨领环
        drawBox(ps, vc, -0.78F, 0.54F, -0.40F, 0.78F, 0.78F, 0.40F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.90F);
        drawBox(ps, vc, -0.48F, -0.44F, 0.32F, -0.28F, 0.42F, 0.40F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.88F);
        drawBox(ps, vc, 0.28F, -0.44F, 0.32F, 0.48F, 0.42F, 0.40F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.88F);

        // 胸口自转双层正交星核
        ps.pushPose();
        ps.translate(0.0F, 0.12F, 0.38F);
        ps.mulPose(Axis.ZP.rotationDegrees(t * 2.2F));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(45.0F));
        drawBox(ps, vc, -0.22F, -0.22F, -0.14F, 0.22F, 0.22F, 0.14F,
                U0_CORE, V0_CORE, U1_CORE, V1_CORE, 1.0F, 1.0F, 1.0F, alpha * 0.96F);
        ps.popPose();
        ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
        drawBox(ps, vc, -0.19F, -0.19F, -0.12F, 0.19F, 0.19F, 0.12F,
                U0_CORE, V0_CORE, U1_CORE, V1_CORE, r, g, b, alpha * 0.92F);
        ps.popPose();

        // 下半身递减透明度星尘碎带（腰腹至渐隐尾迹）
        drawBox(ps, vc, -0.52F, -1.10F, -0.26F, 0.52F, -0.64F, 0.26F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.62F);
        drawBox(ps, vc, -0.36F, -1.52F, -0.20F, 0.36F, -1.14F, 0.20F,
                U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, r, g, b, alpha * 0.38F);
        drawBox(ps, vc, -0.20F, -1.92F, -0.14F, 0.20F, -1.58F, 0.14F,
                U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, r, g, b, alpha * 0.18F);

        // 万法标志性双层外展宽肩甲
        for (int side : new int[]{-1, 1}) {
            ps.pushPose();
            ps.translate(side * 0.96F, 0.62F, 0.0F);
            ps.mulPose(Axis.ZP.rotationDegrees(side * -18.0F));
            drawBox(ps, vc, -0.46F, -0.28F, -0.48F, 0.46F, 0.24F, 0.48F,
                    U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.90F);
            drawBox(ps, vc, -0.54F, 0.08F, -0.52F, 0.54F, 0.30F, 0.52F,
                    U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.92F);
            ps.popPose();
        }

        // 万法皇冠头颅（增效态低头俯首 18°）
        ps.pushPose();
        ps.translate(0.0F, 0.92F, 0.02F);
        ps.mulPose(Axis.XP.rotationDegrees(bowPitch));
        // 暗曜面甲头颅
        drawBox(ps, vc, -0.42F, 0.0F, -0.38F, 0.42F, 0.84F, 0.38F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.92F);
        // 双神瞳
        drawBox(ps, vc, -0.28F, 0.36F, 0.36F, -0.10F, 0.48F, 0.42F,
                U0_CORE, V0_CORE, U1_CORE, V1_CORE, 1.0F, 1.0F, 1.0F, alpha);
        drawBox(ps, vc, 0.10F, 0.36F, 0.36F, 0.28F, 0.48F, 0.42F,
                U0_CORE, V0_CORE, U1_CORE, V1_CORE, 1.0F, 1.0F, 1.0F, alpha);
        // 万法三尖暗金皇冠
        drawBox(ps, vc, -0.46F, 0.78F, -0.42F, 0.46F, 0.96F, 0.42F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.94F);
        drawBox(ps, vc, -0.11F, 0.96F, 0.22F, 0.11F, 1.48F, 0.42F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.95F);
        for (int side : new int[]{-1, 1}) {
            ps.pushPose();
            ps.translate(side * 0.36F, 0.96F, 0.12F);
            ps.mulPose(Axis.ZP.rotationDegrees(side * -22.5F));
            drawBox(ps, vc, -0.09F, 0.0F, -0.12F, 0.09F, 0.44F, 0.12F,
                    U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.94F);
            ps.popPose();
        }
        ps.popPose();
    }

    // ==================== 3D 立体黑曜鎏金神骸巨臂（含 4 根分节尖锐星渊爪） ====================
    private static void drawAdventArm3D(PoseStack ps, VertexConsumer vcArm, net.minecraft.client.renderer.MultiBufferSource buf,
                                        int side, float r, float g, float b,
                                        float alpha, float reach, float t) {
        // 上臂俯仰（待机威严微垂，齐射大幅前抬）
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(-24.0F - reach * 34.0F));
        drawBox(ps, vcArm, -0.22F, -0.74F, -0.22F, 0.22F, 0.04F, 0.22F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.88F);
        // 肘部悬浮古金腕环
        ps.translate(0.0F, -0.74F, 0.0F);
        drawBox(ps, vcArm, -0.27F, -0.10F, -0.27F, 0.27F, 0.08F, 0.27F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.92F);

        // 前臂沿 +Z 朝前方伸出
        ps.mulPose(Axis.XP.rotationDegrees(18.0F - reach * 22.0F));
        drawBox(ps, vcArm, -0.19F, -0.18F, -0.06F, 0.19F, 0.18F, 0.68F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.90F);
        // 层叠古金宽护腕 + 腕背古金菱片
        drawBox(ps, vcArm, -0.25F, -0.22F, 0.36F, 0.25F, 0.22F, 0.72F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.95F);
        ps.pushPose();
        ps.translate(0.0F, 0.24F, 0.54F);
        ps.mulPose(Axis.YP.rotationDegrees(45.0F));
        drawBox(ps, vcArm, -0.11F, -0.04F, -0.11F, 0.11F, 0.05F, 0.11F,
                U0_CORE, V0_CORE, U1_CORE, V1_CORE, 1.0F, 1.0F, 1.0F, alpha * 0.96F);
        ps.popPose();

        // 棱角立体手掌
        ps.translate(0.0F, 0.0F, 0.72F);
        drawBox(ps, vcArm, -0.19F, -0.09F, 0.0F, 0.19F, 0.09F, 0.44F,
                U0_ARMOR, V0_ARMOR, U1_ARMOR, V1_ARMOR, r, g, b, alpha * 0.92F);
        // 掌背古金指根扣
        drawBox(ps, vcArm, -0.21F, 0.04F, 0.32F, 0.21F, 0.12F, 0.46F,
                U0_GOLD, V0_GOLD, U1_GOLD, V1_GOLD, r, g, b, alpha * 0.94F);

        // 掌心悬浮旋转微型星环（齐射时加速亮起）
        ps.pushPose();
        ps.translate(0.0F, -0.18F, 0.24F);
        ps.mulPose(Axis.XP.rotationDegrees(90.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(t * (3.5F + reach * 8.0F) * side));
        drawQuad(ps, buf.getBuffer(RenderType.entityTranslucent(HALO_TEX)), 0.30F + reach * 0.10F, r, g, b, alpha * (0.55F + 0.45F * reach));
        vcArm = buf.getBuffer(RenderType.entityTranslucent(HAND_TEX));
        ps.popPose();

        // 4 根分节尖锐 MC 棱角星渊指爪（拇指外展 + 食/中/无名指两节微曲向前）
        float[] fingerX = {-0.13F, 0.0F, 0.13F};
        float[] fingerLen1 = {0.26F, 0.32F, 0.25F};
        float[] fingerLen2 = {0.22F, 0.26F, 0.21F};
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            ps.translate(fingerX[i], 0.01F, 0.42F);
            ps.mulPose(Axis.YP.rotationDegrees((i - 1) * 7.5F));
            ps.mulPose(Axis.XP.rotationDegrees(10.0F - reach * 12.0F));
            drawBox(ps, vcArm, -0.045F, -0.045F, 0.0F, 0.045F, 0.045F, fingerLen1[i],
                    U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, r, g, b, alpha * 0.94F);
            ps.translate(0.0F, 0.0F, fingerLen1[i] - 0.02F);
            ps.mulPose(Axis.XP.rotationDegrees(22.0F - reach * 16.0F));
            drawBox(ps, vcArm, -0.032F, -0.032F, 0.0F, 0.032F, 0.032F, fingerLen2[i],
                    U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, 1.0F, 1.0F, 1.0F, alpha * 0.96F);
            ps.popPose();
        }
        // 外展拇指爪（按左右手侧向镜像）
        ps.pushPose();
        ps.translate(-side * 0.19F, -0.02F, 0.16F);
        ps.mulPose(Axis.YP.rotationDegrees(-side * 42.0F));
        ps.mulPose(Axis.XP.rotationDegrees(12.0F));
        drawBox(ps, vcArm, -0.048F, -0.048F, 0.0F, 0.048F, 0.048F, 0.22F,
                U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, r, g, b, alpha * 0.94F);
        ps.translate(0.0F, 0.0F, 0.20F);
        ps.mulPose(Axis.XP.rotationDegrees(18.0F));
        drawBox(ps, vcArm, -0.034F, -0.034F, 0.0F, 0.034F, 0.034F, 0.18F,
                U0_CLAW, V0_CLAW, U1_CLAW, V1_CLAW, 1.0F, 1.0F, 1.0F, alpha * 0.96F);
        ps.popPose();

        ps.popPose();
    }

    // ==================== 屏幕低语字幕（仅增效态） ====================
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        AdventState st = ACTIVE.get(mc.player.getId());
        if (st == null || !st.usurper || st.age > 72) return;

        float a = Mth.clamp(st.age / 12.0F, 0.0F, 1.0F) * Mth.clamp((72 - st.age) / 18.0F, 0.0F, 1.0F);
        int ai = (int) (a * 245.0F);
        if (ai <= 8) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        RenderSystem.enableBlend();
        g.drawCenteredString(mc.font, net.minecraft.network.chat.Component.translatable("message.goetyarcana.staff.bow"), sw / 2, sh / 2 + 54, (ai << 24) | 0xF8D88E);
    }

    // ==================== 6 面 3D 盒体与平面原语 ====================
    private static void drawBox(PoseStack ps, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float u0, float v0, float u1, float v1,
                                float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        // +Z 正面 (0.94)
        putFace(m, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                u0, v1, u1, v0, r * 0.94F, g * 0.94F, b * 0.94F, a, 0, 0, 1);
        // -Z 背面 (0.74)
        putFace(m, vc, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                u0, v1, u1, v0, r * 0.74F, g * 0.74F, b * 0.74F, a, 0, 0, -1);
        // -X 左侧 (0.82)
        putFace(m, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0,
                u0, v1, u1, v0, r * 0.82F, g * 0.82F, b * 0.82F, a, -1, 0, 0);
        // +X 右侧 (0.82)
        putFace(m, vc, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                u0, v1, u1, v0, r * 0.82F, g * 0.82F, b * 0.82F, a, 1, 0, 0);
        // +Y 顶面 (1.00)
        putFace(m, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                u0, v1, u1, v0, r, g, b, a, 0, 1, 0);
        // -Y 底面 (0.64)
        putFace(m, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                u0, v1, u1, v0, r * 0.64F, g * 0.64F, b * 0.64F, a, 0, -1, 0);
    }

    private static void putFace(Matrix4f m, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, float x3, float y3, float z3,
                                float u0, float v0, float u1, float v1,
                                float r, float g, float b, float a,
                                float nx, float ny, float nz) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nx, ny, nz).endVertex();
    }

    private static void drawQuad(PoseStack ps, VertexConsumer vc, float half,
                                 float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -half, -half, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, -half, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, half, 0.0F).color(r, g, b, a).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -half, half, 0.0F).color(r, g, b, a).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
