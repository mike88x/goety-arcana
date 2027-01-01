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
 * V5.5 主动技能「万法降临」纯原生 3D + 第一人称演出（零 Mixin · 零黑名单 API）。
 *
 * <p>核心体验细节（完全遵循设计拍板）：
 * 1. 第三人称：高约 5.5 格的星尘万法上半身残影 + 背后三重神环 + 增效俯首致意；
 * 2. 第一人称：视野左右边缘展现双神环弧边（中心准星 100% 净空）；
 * 3. 巨手节制：巨手仅在齐射释放瞬间（0..10 tick ≈ 0.5s）明显伸入视野，随后迅速消散，绝不长时间遮挡；
 * 4. 齐射反馈：齐射瞬间神环产生短暂反向旋转冲击与向外后坐回弹（recoil）。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeAdventFX {

    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final ResourceLocation HAND_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_hand.png");
    private static final ResourceLocation REVENANT =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_revenant.png");
    private static net.minecraft.client.model.geom.ModelPart apparition;

    @SubscribeEvent public static void unload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            apparition = null;
            ACTIVE.clear();
        }
    }

    private static final int FULL_BRIGHT = 0xF000F0;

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
    }

    public static void triggerAdventEnd(int entityId) {
        ACTIVE.remove(entityId);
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

    // ==================== 第三人称：身后 5.5 格星尘巨像残影 ====================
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
            float t = (st.age + pt);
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
                float vt = (st.volleyAge + pt);
                recoil = (float) Math.sin(Mth.clamp(vt / 6.0F, 0.0F, 1.0F) * Math.PI) * 0.45F;
                revSpin = -Mth.clamp(1.0F - vt / 14.0F, 0.0F, 1.0F) * 58.0F;
                handReach = vt <= 10.0F ? (float) Math.sin((vt / 10.0F) * Math.PI) : 0.0F;
            }

            ps.pushPose();
            ps.translate(px - camPos.x, py - camPos.y + 3.1, pz - camPos.z);
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            ps.translate(0.0, 0.0, -1.65 - recoil * 0.55);

            float bowPitch = st.usurper ? 14.0F * appear : 0.0F;
            float rCol = st.usurper ? 1.00F : 0.96F;
            float gCol = st.usurper ? 0.56F : 0.88F;
            float bCol = st.usurper ? 0.66F : 1.00F;

            // 主神环（外环 + 逆转内环）
            VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
            ps.pushPose();
            ps.translate(0.0, 0.9, -0.35 - recoil * 0.35);
            ps.mulPose(Axis.ZP.rotationDegrees(t * 1.4F + revSpin));
            drawQuad(ps, vcHalo, 2.85F + recoil * 0.4F, rCol, gCol, bCol, alpha * 0.88F);
            ps.popPose();

            ps.pushPose();
            ps.translate(0.0, 0.9, -0.25 - recoil * 0.25);
            ps.mulPose(Axis.ZP.rotationDegrees(-t * 2.2F - revSpin * 1.4F));
            drawQuad(ps, vcHalo, 1.95F + recoil * 0.25F, 0.55F, 0.90F, 1.00F, alpha * 0.72F);
            ps.popPose();

            // Highlight the schools represented in the server-approved queue.
            for (int i = 0; i < 11; i++) {
                if ((st.schoolMask & 1 << i) == 0) continue;
                float[] rgb = OmniforgeRitualFX.SCHOOL_RGB[i];
                ps.pushPose();
                ps.translate(0, .9, -.2);
                ps.mulPose(Axis.ZP.rotationDegrees(t * 1.4F + revSpin + i * (360F / 11)));
                ps.translate(0, 2.62 + recoil * .4, 0);
                drawQuad(ps, vcHalo, .18F + handReach * .1F, rgb[0], rgb[1], rgb[2], alpha);
                ps.popPose();
            }

            // Bake a separate P8 rig so the apparition cannot mutate a live boss renderer.
            if (apparition == null) {
                apparition = mc.getEntityModels().bakeLayer(com.goetyarcana.client.model.OmniforgeRevenantModel.LAYER_LOCATION)
                        .getChild("omniforge_root").getChild("form_final");
                apparition.getChild("final_ring").visible = false;
            }
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180));
            ps.scale(1.72F, -1.72F, 1.72F);
            apparition.getChild("final_crown").xRot = bowPitch * Mth.DEG_TO_RAD;
            apparition.getChild("final_limbs").xRot = -handReach * .45F;
            apparition.render(ps, buf.getBuffer(RenderType.entityTranslucent(REVENANT)), FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, rCol, gCol, bCol, alpha * .72F);
            ps.popPose();

            // 巨像俯首剪影（双侧星尘巨手同步伸出）
            VertexConsumer vcHand = buf.getBuffer(RenderType.entityTranslucent(HAND_TEX));
            ps.pushPose();
            ps.mulPose(Axis.XP.rotationDegrees(bowPitch));
            float hExt = 0.25F + handReach * 2.15F;
            for (int side : new int[]{-1, 1}) {
                ps.pushPose();
                ps.translate(side * (1.85 + handReach * 0.25), 0.1 - handReach * 0.15, hExt);
                ps.mulPose(Axis.YP.rotationDegrees(side * -18.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(side * -12.0F));
                ps.scale(side, 1F, 1F);
                drawQuad(ps, vcHand, 0.95F + handReach * 0.25F, rCol, gCol, bCol, alpha * (0.35F + 0.65F * handReach));
                ps.popPose();
            }
            ps.popPose();

            ps.popPose();
        }
    }

    // ==================== 第一人称：两侧神环弧边 + 仅释放瞬间伸入巨手 ====================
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
            // 巨手仅在 0..10 tick（~0.5s）明显伸入视野，其余时间不遮挡
            if (vt <= 10.0F) {
                handFlash = (float) Math.sin((vt / 10.0F) * Math.PI);
            }
        }

        PoseStack ps = event.getPoseStack();
        MultiBufferSource buf = event.getMultiBufferSource();
        float rCol = st.usurper ? 1.00F : 0.96F;
        float gCol = st.usurper ? 0.56F : 0.88F;
        float bCol = st.usurper ? 0.66F : 1.00F;

        // 两侧边缘神环弧边（中心准星 100% 净空）
        VertexConsumer vcHalo = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));
        for (int side : new int[]{-1, 1}) {
            ps.pushPose();
            ps.translate(side * (1.16 + recoil * 0.55), 0.06 - recoil * 0.08, -1.25 - recoil * 0.25);
            ps.mulPose(Axis.ZP.rotationDegrees(side * (t * 1.8F + revSpin)));
            drawQuad(ps, vcHalo, 0.72F + recoil * 0.12F, rCol, gCol, bCol, alpha * 0.62F);
            ps.popPose();
        }

        // 巨手仅在齐射释放瞬间（handFlash > 0）明显伸入视野边缘
        if (handFlash > 0.03F) {
            VertexConsumer vcHand = buf.getBuffer(RenderType.entityTranslucent(HAND_TEX));
            ps.pushPose();
            ps.translate(-0.97 + handFlash * 0.16, 0.42 - handFlash * 0.22, -1.15 - handFlash * 0.18);
            ps.mulPose(Axis.ZP.rotationDegrees(-24.0F + handFlash * 10.0F));
            ps.mulPose(Axis.XP.rotationDegrees(18.0F));
            drawQuad(ps, vcHand, 0.48F + handFlash * 0.10F, rCol, gCol, bCol, alpha * handFlash * 0.92F);
            ps.popPose();
        }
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
